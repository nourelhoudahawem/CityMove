package com.citymove.server.messaging;

import com.citymove.common.messaging.IncidentMessage;
import com.citymove.common.model.Incident;
import com.citymove.server.repository.NetworkRepository;

import javax.jms.JMSException;

/** Stocke un incident puis le place dans la Queue des incidents. */
public final class IncidentPublicationService {

    private final NetworkRepository repository;
    private final JmsIncidentProducer producer;

    public IncidentPublicationService(NetworkRepository repository, JmsIncidentProducer producer) {
        if (repository == null || producer == null) {
            throw new IllegalArgumentException("Le depot et le producteur d'incidents sont obligatoires.");
        }
        this.repository = repository;
        this.producer = producer;
    }

    public void publish(Incident incident) throws JMSException {
        repository.saveIncident(incident);
        producer.publish(IncidentMessage.from(incident));
    }
}
