package com.citymove.common.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AppConfigTest {
    private static final String HOST_PROPERTY = "citymove.corba.initialHost";
    private static final String PORT_PROPERTY = "citymove.corba.initialPort";
    private final String previousHost = System.getProperty(HOST_PROPERTY);
    private final String previousPort = System.getProperty(PORT_PROPERTY);

    @AfterEach
    void restoreProperties() {
        restore(HOST_PROPERTY, previousHost);
        restore(PORT_PROPERTY, previousPort);
    }

    @Test
    void defaultsRemainTheSharedCityMoveEndpoints() {
        System.clearProperty(HOST_PROPERTY);
        System.clearProperty(PORT_PROPERTY);
        assertEquals(AppConfig.ORBD_HOST, AppConfig.corbaInitialHost());
        assertEquals(AppConfig.ORBD_PORT, AppConfig.corbaInitialPort());
    }

    @Test
    void explicitPropertiesAllowAnIsolatedCorbaEndpoint() {
        System.setProperty(HOST_PROPERTY, "127.0.0.1");
        System.setProperty(PORT_PROPERTY, "49173");
        assertEquals("127.0.0.1", AppConfig.corbaInitialHost());
        assertEquals(49173, AppConfig.corbaInitialPort());
    }

    private static void restore(String key, String value) {
        if (value == null) System.clearProperty(key);
        else System.setProperty(key, value);
    }
}
