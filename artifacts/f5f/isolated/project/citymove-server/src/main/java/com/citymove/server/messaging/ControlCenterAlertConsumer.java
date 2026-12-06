package com.citymove.server.messaging;

/** Client console de demonstration pour les alertes du centre de controle. */
public final class ControlCenterAlertConsumer {

    private ControlCenterAlertConsumer() {
    }

    public static void main(String[] args) throws Exception {
        JmsConsoleRunner.runAlerts("Centre de controle");
    }
}
