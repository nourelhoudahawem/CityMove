package com.citymove.server.messaging;

import com.citymove.common.model.BusState;
import com.citymove.common.model.IncidentType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NetworkEventServiceTest {
    @Test
    void shouldClassifyRecoveryAndPreserveExistingIncidentTypes() {
        assertEquals(IncidentType.REPRISE_SERVICE,
                NetworkEventService.incidentTypeFor(BusState.EN_PANNE, BusState.EN_SERVICE));
        assertEquals(IncidentType.REPRISE_SERVICE,
                NetworkEventService.incidentTypeFor(BusState.HORS_LIGNE, BusState.EN_SERVICE));
        assertEquals(IncidentType.REPRISE_SERVICE,
                NetworkEventService.incidentTypeFor(BusState.EN_RETARD, BusState.EN_SERVICE));
        assertEquals(IncidentType.PANNE,
                NetworkEventService.incidentTypeFor(BusState.EN_SERVICE, BusState.EN_PANNE));
        assertEquals(IncidentType.RETARD,
                NetworkEventService.incidentTypeFor(BusState.EN_SERVICE, BusState.EN_RETARD));
        assertEquals(IncidentType.SIGNAL_PERDU,
                NetworkEventService.incidentTypeFor(BusState.EN_SERVICE, BusState.HORS_LIGNE));
    }
}
