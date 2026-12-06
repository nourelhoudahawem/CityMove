package com.citymove.server.messaging;

import com.citymove.common.messaging.AlertMessage;
import com.citymove.common.model.Alert;
import com.citymove.server.repository.NetworkRepository;

import javax.jms.JMSException;

/** Stocke une alerte puis la diffuse aux abonnés du Topic. */
public final class AlertPublicationService {

    private final NetworkRepository repository;
    private final JmsAlertProducer producer;

    public AlertPublicationService(NetworkRepository repository, JmsAlertProducer producer) {
        if (repository == null || producer == null) {
            throw new IllegalArgumentException("Le depot et le producteur d'alertes sont obligatoires.");
        }
        this.repository = repository;
        this.producer = producer;
    }

    public void publish(Alert alert) throws JMSException {
        repository.saveAlert(alert);
        producer.publish(AlertMessage.from(alert));
    }
}
