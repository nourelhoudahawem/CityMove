package com.citymove.server.messaging;

import com.citymove.common.messaging.JmsJndiConnection;
import com.citymove.common.messaging.JmsMessageOutbox;

import com.citymove.common.config.AppConfig;
import com.citymove.common.messaging.IncidentMessage;
import com.citymove.common.messaging.JmsMessageCodec;

import javax.jms.JMSException;
import javax.jms.Queue;
import javax.naming.NamingException;

/** Envoie les incidents JSON dans la Queue CityMove. */
public final class JmsIncidentProducer implements AutoCloseable {

    private final JmsJndiConnection jms;
    private final JmsMessageOutbox outbox;
    private final Queue queue;

    public JmsIncidentProducer() throws NamingException, JMSException {
        this.jms = new JmsJndiConnection();
        try {
            this.queue = (Queue) jms.lookupDestination(AppConfig.JNDI_INCIDENTS_QUEUE);
            this.outbox = new JmsMessageOutbox(jms, "citymove-incident-outbox");
        } catch (NamingException | RuntimeException ex) {
            jms.close();
            throw ex;
        }
    }

    public void publish(IncidentMessage message) throws JMSException {
        outbox.enqueue(queue, JmsMessageCodec.encodeIncident(message));
    }

    public int pendingCount() { return outbox.pendingCount(); }

    @Override
    public void close() throws JMSException {
        outbox.close();
        jms.close();
    }
}
