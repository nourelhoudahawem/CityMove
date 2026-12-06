package com.citymove.server.messaging;

import com.citymove.common.model.Alert;
import com.citymove.common.model.AlertSeverity;
import com.citymove.common.model.Bus;
import com.citymove.common.model.BusState;
import com.citymove.common.model.Incident;
import com.citymove.common.model.IncidentType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jms.JMSException;
import java.util.UUID;

/** Transforme les changements importants du reseau en alertes et incidents. */
public final class NetworkEventService {

    private static final Logger LOGGER = LoggerFactory.getLogger(NetworkEventService.class);

    private final AlertPublicationService alertPublication;
    private final IncidentPublicationService incidentPublication;

    public NetworkEventService(AlertPublicationService alertPublication,
                               IncidentPublicationService incidentPublication) {
        if (alertPublication == null || incidentPublication == null) {
            throw new IllegalArgumentException("Les services de publication sont obligatoires.");
        }
        this.alertPublication = alertPublication;
        this.incidentPublication = incidentPublication;
    }

    /** Appelé seulement quand l'etat d'un bus change, pas pour chaque telemetrie. */
    public void onStatusChanged(Bus previous, Bus current) {
        if (previous == null || current == null || previous.getStatus() == current.getStatus()) {
            return;
        }

        long now = System.currentTimeMillis();
        IncidentType type = incidentTypeFor(previous.getStatus(), current.getStatus());
        AlertSeverity severity = severityFor(current.getStatus());
        String description = "Etat du bus " + current.getId() + " : " + previous.getStatus()
                + " -> " + current.getStatus();

        Alert alert = new Alert(UUID.randomUUID().toString(), current.getId(), type, severity,
                description, now, false);
        Incident incident = new Incident(UUID.randomUUID().toString(), current.getId(), current.getLineId(),
                type, description, now, false, 0L);

        try {
            alertPublication.publish(alert);
        } catch (JMSException ex) {
            LOGGER.error("Alerte {} conservee localement mais non diffusee.", alert.getId(), ex);
        }
        try {
            incidentPublication.publish(incident);
        } catch (JMSException ex) {
            LOGGER.error("Incident {} conserve localement mais non envoye.", incident.getId(), ex);
        }
    }

    static IncidentType incidentTypeFor(BusState previous, BusState current) {
        if (current == BusState.EN_SERVICE && previous != BusState.EN_SERVICE) {
            return IncidentType.REPRISE_SERVICE;
        }
        BusState state = current;
        if (state == BusState.EN_PANNE) {
            return IncidentType.PANNE;
        }
        if (state == BusState.EN_RETARD) {
            return IncidentType.RETARD;
        }
        if (state == BusState.HORS_LIGNE) {
            return IncidentType.SIGNAL_PERDU;
        }
        return IncidentType.AUTRE;
    }

    private static AlertSeverity severityFor(BusState state) {
        if (state == BusState.EN_PANNE) {
            return AlertSeverity.CRITICAL;
        }
        if (state == BusState.EN_SERVICE) {
            return AlertSeverity.INFO;
        }
        return AlertSeverity.WARNING;
    }
}
