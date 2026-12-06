package com.citymove.server.messaging;

/** Client console de demonstration pour les alertes publiques aux passagers. */
public final class PassengerAlertConsumer {

    private PassengerAlertConsumer() {
    }

    public static void main(String[] args) throws Exception {
        JmsConsoleRunner.runAlerts("Information voyageurs");
    }
}
