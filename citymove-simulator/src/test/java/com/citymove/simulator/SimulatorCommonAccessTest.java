package com.citymove.simulator;

import com.citymove.common.config.AppConfig;
import com.citymove.corba.BusStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SimulatorCommonAccessTest {

    @Test
    void simulatorCanAccessSharedConfigAndCorbaEnums() {
        assertEquals(9090, AppConfig.TCP_SERVER_PORT);
        assertEquals(BusStatus.EN_SERVICE, BusStatus.from_int(BusStatus._EN_SERVICE));
    }
}
