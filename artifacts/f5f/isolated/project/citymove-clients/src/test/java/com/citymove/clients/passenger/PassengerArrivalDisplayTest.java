package com.citymove.clients.passenger;

import com.citymove.corba.BusDTO;
import com.citymove.corba.BusStatus;
import com.citymove.corba.EtaDTO;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PassengerArrivalDisplayTest {
    private static final LocalTime NOW = LocalTime.of(10, 30);

    private BusDTO bus(BusStatus status, double speed) {
        return new BusDTO("BUS-01", "PLATE", "L1", 100, 100, speed, status, "ST-2", 1L);
    }

    private EtaDTO eta(BusStatus status, String busId, String lineId, String stationId, int minutes) {
        return new EtaDTO(busId, "PLATE", lineId, stationId, minutes, status);
    }

    @Test void separatesRemainingTimeFromBusStatusAndFormatsServerEta() {
        PassengerArrivalDisplay.Row row = PassengerArrivalDisplay.create(bus(BusStatus.EN_SERVICE, 30),
                eta(BusStatus.EN_SERVICE, "BUS-01", "L1", "ST-2", 5), "L1", "ST-2", NOW);

        assertEquals("In service", row.busStatus);
        assertEquals("5 min", row.timeRemaining);
        assertEquals("10:35", row.estimatedArrival);
    }

    @Test void preservesAllKnownBusStatesAndReportsUnknownState() {
        assertEquals("In service", PassengerArrivalDisplay.status(BusStatus.EN_SERVICE));
        assertEquals("Delayed", PassengerArrivalDisplay.status(BusStatus.EN_RETARD));
        assertEquals("Breakdown", PassengerArrivalDisplay.status(BusStatus.EN_PANNE));
        assertEquals("Out of service", PassengerArrivalDisplay.status(BusStatus.HORS_LIGNE));
        assertEquals("Unavailable", PassengerArrivalDisplay.status(null));
    }

    @Test void withholdsEtaForMissingOrMismatchedServerData() {
        BusDTO bus = bus(BusStatus.EN_SERVICE, 30);
        assertUnavailable(PassengerArrivalDisplay.create(bus, null, "L1", "ST-2", NOW));
        assertUnavailable(PassengerArrivalDisplay.create(bus,
                eta(BusStatus.EN_SERVICE, "BUS-02", "L1", "ST-2", 5), "L1", "ST-2", NOW));
        assertUnavailable(PassengerArrivalDisplay.create(bus,
                eta(BusStatus.EN_SERVICE, "BUS-01", "L2", "ST-2", 5), "L1", "ST-2", NOW));
        assertUnavailable(PassengerArrivalDisplay.create(bus,
                eta(BusStatus.EN_SERVICE, "BUS-01", "L1", "ST-3", 5), "L1", "ST-2", NOW));
        assertUnavailable(PassengerArrivalDisplay.create(bus,
                eta(BusStatus.EN_RETARD, "BUS-01", "L1", "ST-2", 5), "L1", "ST-2", NOW));
        assertUnavailable(PassengerArrivalDisplay.create(bus,
                eta(null, "BUS-01", "L1", "ST-2", 5), "L1", "ST-2", NOW));
    }

    @Test void withholdsEtaForUnavailableBusStatesOrInvalidSpeed() {
        assertUnavailable(PassengerArrivalDisplay.create(bus(BusStatus.EN_PANNE, 0),
                eta(BusStatus.EN_PANNE, "BUS-01", "L1", "ST-2", 5), "L1", "ST-2", NOW));
        assertUnavailable(PassengerArrivalDisplay.create(bus(BusStatus.HORS_LIGNE, 0),
                eta(BusStatus.HORS_LIGNE, "BUS-01", "L1", "ST-2", 5), "L1", "ST-2", NOW));
        assertUnavailable(PassengerArrivalDisplay.create(bus(BusStatus.EN_SERVICE, 0),
                eta(BusStatus.EN_SERVICE, "BUS-01", "L1", "ST-2", 5), "L1", "ST-2", NOW));
        assertUnavailable(PassengerArrivalDisplay.create(bus(BusStatus.EN_SERVICE, Double.NaN),
                eta(BusStatus.EN_SERVICE, "BUS-01", "L1", "ST-2", 5), "L1", "ST-2", NOW));
        assertUnavailable(PassengerArrivalDisplay.create(bus(BusStatus.EN_SERVICE, 30),
                eta(BusStatus.EN_SERVICE, "BUS-01", "L1", "ST-2", -1), "L1", "ST-2", NOW));
    }

    private static void assertUnavailable(PassengerArrivalDisplay.Row row) {
        assertEquals("—", row.timeRemaining);
        assertEquals("Unavailable", row.estimatedArrival);
    }
}
