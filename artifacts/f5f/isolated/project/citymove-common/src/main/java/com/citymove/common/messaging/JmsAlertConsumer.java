package com.citymove.common.messaging;

import com.citymove.common.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jms.JMSException;
import javax.jms.Topic;
import javax.naming.NamingException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Abonne un client au Topic des alertes. Plusieurs instances reçoivent chaque alerte. */
public final class JmsAlertConsumer implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger(JmsAlertConsumer.class);

    private JmsJndiConnection jms;
    private JmsTextSubscription subscription;
    private boolean closed;
    private final AtomicBoolean receiving = new AtomicBoolean();

    public JmsAlertConsumer() throws NamingException, JMSException {
        this(false);
    }

    public JmsAlertConsumer(boolean autoConnect) throws NamingException, JMSException {
        if (autoConnect) {
            try {
                ensureSubscription();
            } catch (JMSException ex) {
                LOGGER.debug("Broker JMS indisponible lors de la création du consommateur d'alertes; abonnement différé.", ex);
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

    public AlertMessage receive(long timeoutMillis) throws JMSException {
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
            return json == null ? null : JmsMessageCodec.decodeAlert(json);
        } catch (JMSException ex) {
            synchronized (this) {
                if (subscription != null) closeQuietly();
            }
            throw ex;
        } catch (NamingException ex) {
            synchronized (this) { closeQuietly(); }
            JMSException failure = new JMSException("Impossible de résoudre le Topic des alertes.");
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
            Topic topic = (Topic) jms.lookupDestination(AppConfig.JNDI_ALERTS_TOPIC);
            subscription = new JmsTextSubscription(jms.connection(), topic);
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
