package com.citymove.common.messaging;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JmsMessageCodecTest {

    @Test
    void shouldRoundTripAlertAndIncidentJsonMessages() {
        for (String eventType : new String[]{"PANNE", "RETARD", "SIGNAL_PERDU", "REPRISE_SERVICE"}) {
            AlertMessage alert = new AlertMessage("A-" + eventType, "BUS-1", eventType,
                    "REPRISE_SERVICE".equals(eventType) ? "INFO" : "CRITICAL",
                    "Evenement " + eventType, 100L, false);
            AlertMessage decodedAlert = JmsMessageCodec.decodeAlert(JmsMessageCodec.encodeAlert(alert));
            assertEquals("A-" + eventType, decodedAlert.getId());
            assertEquals(eventType, decodedAlert.getAlertType());
            assertFalse(decodedAlert.isAcknowledged());

            IncidentMessage incident = new IncidentMessage("I-" + eventType, "BUS-1", "L1", eventType,
                    "Incident " + eventType, 101L, false, 0L);
            IncidentMessage decodedIncident = JmsMessageCodec.decodeIncident(JmsMessageCodec.encodeIncident(incident));
            assertEquals("I-" + eventType, decodedIncident.getId());
            assertEquals("L1", decodedIncident.getLineId());
            assertEquals(eventType, decodedIncident.getIncidentType());
            assertEquals(101L, decodedIncident.getReportedAt());
        }
    }

    @Test
    void shouldRejectInvalidMessages() {
        assertThrows(IllegalArgumentException.class, () -> JmsMessageCodec.decodeAlert("not-json"));
        assertThrows(IllegalArgumentException.class, () -> JmsMessageCodec.encodeIncident(
                new IncidentMessage("", "BUS-1", "L1", "PANNE", "Incident", 1L, false, 0L)));
    }
}
