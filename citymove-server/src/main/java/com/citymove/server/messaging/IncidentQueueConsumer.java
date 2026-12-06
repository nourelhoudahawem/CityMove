package com.citymove.server.messaging;

/** Client console de demonstration pour la file des incidents. */
public final class IncidentQueueConsumer {

    private IncidentQueueConsumer() {
    }

    public static void main(String[] args) throws Exception {
        JmsConsoleRunner.runIncidents();
    }
}
