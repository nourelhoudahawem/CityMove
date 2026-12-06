package com.citymove.common.messaging;

import com.citymove.common.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.Destination;
import javax.jms.JMSException;
import javax.jms.MessageProducer;
import javax.jms.Session;
import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;

/** Connexion JMS dont la ConnectionFactory et les destinations sont resolues par JNDI. */
public final class JmsJndiConnection implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger(JmsJndiConnection.class);

    private final Context context;
    private final ConnectionFactory factory;
    private Connection connection;
    private boolean closed;

    public JmsJndiConnection() throws NamingException, JMSException {
        Context newContext = new InitialContext();
        try {
            this.context = newContext;
            this.factory = (ConnectionFactory) newContext.lookup(AppConfig.JNDI_CONNECTION_FACTORY);
        } catch (NamingException | RuntimeException ex) {
            closeQuietly(connection);
            try {
                newContext.close();
            } catch (NamingException ignored) {
                // Preserve the original connection error.
            }
            throw ex;
        }
    }

    public Destination lookupDestination(String jndiName) throws NamingException {
        return (Destination) context.lookup(jndiName);
    }

    public synchronized void send(Destination destination, String text) throws JMSException {
        ensureOpen();
        reconnectIfNeeded();
        Session session = null;
        MessageProducer producer = null;
        try {
            session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            producer = session.createProducer(destination);
            producer.send(session.createTextMessage(text));
        } catch (JMSException ex) {
            closeConnection();
            throw ex;
        } finally {
            closeQuietly(producer);
            closeQuietly(session);
        }
    }

    public synchronized Connection connection() throws JMSException {
        ensureOpen();
        reconnectIfNeeded();
        return connection;
    }

    @Override
    public synchronized void close() throws JMSException {
        closed = true;
        try {
            if (connection != null) connection.close();
            connection = null;
        } finally {
            try {
                context.close();
            } catch (NamingException ex) {
                LOGGER.warn("Impossible de fermer le contexte JNDI.", ex);
            }
        }
    }

    private void reconnectIfNeeded() throws JMSException {
        if (connection == null) reconnect();
    }

    private void reconnect() throws JMSException {
        Connection next = factory.createConnection();
        try { next.start(); connection = next; }
        catch (JMSException ex) { closeQuietly(next); throw ex; }
    }

    private void closeConnection() {
        Connection failed = connection; connection = null; closeQuietly(failed);
    }

    private void ensureOpen() throws JMSException {
        if (closed) throw new JMSException("La connexion JMS est fermée.");
    }

    private static void closeQuietly(MessageProducer producer) {
        if (producer != null) {
            try {
                producer.close();
            } catch (JMSException ex) {
                LOGGER.debug("Erreur lors de la fermeture du producteur JMS.", ex);
            }
        }
    }

    private static void closeQuietly(Session session) {
        if (session != null) {
            try {
                session.close();
            } catch (JMSException ex) {
                LOGGER.debug("Erreur lors de la fermeture de la session JMS.", ex);
            }
        }
    }

    private static void closeQuietly(Connection connection) {
        if (connection != null) {
            try {
                connection.close();
            } catch (JMSException ex) {
                LOGGER.debug("Erreur lors de la fermeture de la connexion JMS.", ex);
            }
        }
    }
}
