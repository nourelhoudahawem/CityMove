package com.citymove.common.messaging;

import javax.jms.Connection;
import javax.jms.Destination;
import javax.jms.JMSException;
import javax.jms.Message;
import javax.jms.MessageConsumer;
import javax.jms.Session;
import javax.jms.TextMessage;

/** Abonnement JMS bloquant a une destination, avec fermeture explicite des ressources. */
public final class JmsTextSubscription implements AutoCloseable {

    private final Session session;
    private final MessageConsumer consumer;

    public JmsTextSubscription(Connection connection, Destination destination) throws JMSException {
        this.session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
        MessageConsumer newConsumer = null;
        try {
            newConsumer = session.createConsumer(destination);
            this.consumer = newConsumer;
        } catch (JMSException ex) {
            closeQuietly(newConsumer);
            try {
                session.close();
            } catch (JMSException ignored) {
                // Preserve the original subscription error.
            }
            throw ex;
        }
    }

    public String receive(long timeoutMillis) throws JMSException {
        Message message = consumer.receive(timeoutMillis);
        if (message == null) {
            return null;
        }
        if (!(message instanceof TextMessage)) {
            throw new JMSException("Un message JMS texte etait attendu.");
        }
        return ((TextMessage) message).getText();
    }

    @Override
    public void close() throws JMSException {
        try {
            consumer.close();
        } finally {
            session.close();
        }
    }

    private static void closeQuietly(MessageConsumer consumer) {
        if (consumer != null) {
            try {
                consumer.close();
            } catch (JMSException ignored) {
                // Preserve the original subscription error.
            }
        }
    }
}
