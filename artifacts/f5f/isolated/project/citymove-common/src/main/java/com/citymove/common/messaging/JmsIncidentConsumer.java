package com.citymove.common.messaging;

import com.citymove.common.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jms.JMSException;
import javax.jms.Queue;
import javax.naming.NamingException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Recoit les incidents CityMove depuis la Queue. */
public final class JmsIncidentConsumer implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger(JmsIncidentConsumer.class);

    private JmsJndiConnection jms;
    private JmsTextSubscription subscription;
    private boolean closed;
    private final AtomicBoolean receiving = new AtomicBoolean();

    public JmsIncidentConsumer() throws NamingException, JMSException {
        this(false);
    }

    public JmsIncidentConsumer(boolean autoConnect) throws NamingException, JMSException {
        if (autoConnect) {
            try {
                ensureSubscription();
            } catch (JMSException ex) {
                LOGGER.debug("Broker JMS indisponible lors de la création du consommateur d'incidents; abonnement différé.", ex);
            }
        }
    }

    public synchronized void subscribe() throws NamingException, JMSException {
        if (closed) throw new JMSException("Le consommateur JMS est fermé.");
        ensureSubscription();
    }

    public synchronized boolean isConnected() {
        return subscription != null && !closed;
    }

    public IncidentMessage receive(long timeoutMillis) throws JMSException {
        if (!receiving.compareAndSet(false, true))
            throw new JMSException("Une réception est déjà en cours sur ce consommateur.");
        JmsTextSubscription current;
        try {
            synchronized (this) {
                if (closed) throw new JMSException("Le consommateur JMS est fermé.");
                ensureSubscription();
                current = subscription;
            }
            String json = current.receive(timeoutMillis);
            return json == null ? null : JmsMessageCodec.decodeIncident(json);
        } catch (JMSException ex) {
            synchronized (this) {
                if (subscription != null) closeQuietly();
            }
            throw ex;
        } catch (NamingException ex) {
            synchronized (this) { closeQuietly(); }
            JMSException failure = new JMSException("Impossible de résoudre la Queue des incidents.");
            failure.setLinkedException(ex);
            throw failure;
        } finally {
            receiving.set(false);
        }
    }

    @Override
    public synchronized void close() throws JMSException {
        if (closed) return;
        closed = true;
        closeResources();
    }

    private void ensureSubscription() throws NamingException, JMSException {
        if (subscription != null) return;
        jms = new JmsJndiConnection();
        try {
            Queue queue = (Queue) jms.lookupDestination(AppConfig.JNDI_INCIDENTS_QUEUE);
            subscription = new JmsTextSubscription(jms.connection(), queue);
        } catch (NamingException | JMSException | RuntimeException ex) {
            closeQuietly();
            throw ex;
        }
    }

    private void closeQuietly() {
        try { closeResources(); }
        catch (JMSException ignored) { }
    }

    private void closeResources() throws JMSException {
        JMSException failure = null;
        try {
            if (subscription != null) subscription.close();
        } catch (JMSException ex) {
            failure = ex;
        } finally {
            subscription = null;
            if (jms != null) {
                try { jms.close(); }
                catch (JMSException ex) { if (failure == null) failure = ex; }
                finally { jms = null; }
            }
        }
        if (failure != null) throw failure;
    }
}
