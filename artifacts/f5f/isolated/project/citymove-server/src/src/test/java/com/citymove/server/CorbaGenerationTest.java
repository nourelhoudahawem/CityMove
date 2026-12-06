package com.citymove.server;

import com.citymove.corba.BusDTO;
import com.citymove.corba.BusStatus;
import com.citymove.corba.CityMoveException;
import com.citymove.corba.EtaDTO;
import com.citymove.corba.LineDTO;
import com.citymove.corba.PassengerServicePOA;
import com.citymove.corba.StationDTO;
import com.citymove.corba.ScheduledArrivalDTO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CorbaGenerationTest {

    @Test
    void generatedCorbaSkeletonAndDtosAreUsableInServer() throws CityMoveException {
        PassengerServicePOA minimalSkeleton = new PassengerServicePOA() {
            @Override
            public LineDTO[] getLines() {
                return new LineDTO[0];
            }

            @Override
            public StationDTO[] getStationsForLine(String lineId) {
                return new StationDTO[0];
            }

            @Override
            public BusDTO[] getBusesForLine(String lineId) {
                BusDTO bus = new BusDTO(
                        "BUS-1", "123-TN-45", lineId,
                        100.0, 200.0, 35.0,
                        BusStatus.EN_SERVICE, "ST-1", System.currentTimeMillis()
                );
                return new BusDTO[]{bus};
            }

            @Override
            public EtaDTO[] getEstimatedArrivals(String stationId) {
                return new EtaDTO[0];
            }

            @Override
            public ScheduledArrivalDTO[] getScheduledArrivals(String stationId) {
                return new ScheduledArrivalDTO[0];
            }
        };

        BusDTO[] buses = minimalSkeleton.getBusesForLine("L1");
        assertNotNull(buses);
        assertEquals(1, buses.length);
        assertEquals("BUS-1", buses[0].id);
        assertEquals(BusStatus.EN_SERVICE, buses[0].status);
    }
}
