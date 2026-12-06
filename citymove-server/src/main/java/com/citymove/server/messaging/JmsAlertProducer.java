package com.citymove.server.messaging;

import com.citymove.common.messaging.JmsJndiConnection;
import com.citymove.common.messaging.JmsMessageOutbox;

import com.citymove.common.config.AppConfig;
import com.citymove.common.messaging.AlertMessage;
import com.citymove.common.messaging.JmsMessageCodec;

import javax.jms.JMSException;
import javax.jms.Topic;
import javax.naming.NamingException;

/** Publie les alertes JSON sur le Topic CityMove. */
public final class JmsAlertProducer implements AutoCloseable {

    private final JmsJndiConnection jms;
    private final JmsMessageOutbox outbox;
    private final Topic topic;

    public JmsAlertProducer() throws NamingException, JMSException {
        this.jms = new JmsJndiConnection();
        try {
            this.topic = (Topic) jms.lookupDestination(AppConfig.JNDI_ALERTS_TOPIC);
            this.outbox = new JmsMessageOutbox(jms, "citymove-alert-outbox");
        } catch (NamingException | RuntimeException ex) {
            jms.close();
            throw ex;
        }
    }

    public void publish(AlertMessage message) throws JMSException {
        outbox.enqueue(topic, JmsMessageCodec.encodeAlert(message));
    }

    public int pendingCount() { return outbox.pendingCount(); }

    @Override
    public void close() throws JMSException {
        outbox.close();
        jms.close();
    }
}
