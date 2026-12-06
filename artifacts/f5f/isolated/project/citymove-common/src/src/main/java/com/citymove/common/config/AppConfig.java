package com.citymove.common.config;

/**
 * Parametres reseau et middleware centralises pour CityMove.
 */
public final class AppConfig {

    public static final String ORBD_HOST = "localhost";
    public static final int ORBD_PORT = 1050;

    public static String corbaInitialHost() {
        String value = System.getProperty("citymove.corba.initialHost");
        return value == null || value.trim().isEmpty() ? ORBD_HOST : value.trim();
    }

    public static int corbaInitialPort() {
        String value = System.getProperty("citymove.corba.initialPort");
        return value == null || value.trim().isEmpty() ? ORBD_PORT : Integer.parseInt(value.trim());
    }

    public static final String TCP_SERVER_HOST = "localhost";
    public static final int TCP_SERVER_PORT = 9090;
    public static final String TCP_SERVER_BIND_ADDRESS = "127.0.0.1";

    public static String tcpServerBindAddress() {
        String value = System.getProperty("citymove.tcp.bindAddress");
        return value == null || value.trim().isEmpty() ? TCP_SERVER_BIND_ADDRESS : value.trim();
    }

    public static final String ACTIVEMQ_BROKER_URL = "tcp://localhost:61616";
    public static final String JNDI_CONNECTION_FACTORY = "connectionFactory";
    public static final String JNDI_ALERTS_TOPIC = "CityMoveAlerts";
    public static final String JNDI_INCIDENTS_QUEUE = "CityMoveIncidents";
    public static final String ACTIVEMQ_ALERTS_TOPIC = "citymove.alerts";
    public static final String ACTIVEMQ_INCIDENTS_QUEUE = "citymove.incidents";
    public static final long BUS_COMMUNICATION_TIMEOUT_MS = 30000L;
    public static final long BUS_COMMUNICATION_CHECK_INTERVAL_MS = 5000L;

    public static final String CORBA_ADMIN_SERVICE = "CityMoveAdminService";
    public static final String CORBA_CONTROL_SERVICE = "CityMoveControlService";
    public static final String CORBA_PASSENGER_SERVICE = "CityMovePassengerService";

    private AppConfig() {
    }
}
