package com.citymove.server.messaging;

import com.citymove.common.messaging.JmsAlertConsumer;
import com.citymove.common.messaging.JmsIncidentConsumer;

import com.citymove.common.messaging.AlertMessage;
import com.citymove.common.messaging.IncidentMessage;
import com.citymove.common.messaging.JmsMessageCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jms.JMSException;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Boucle console partagee par les trois petits clients de demonstration JMS. */
final class JmsConsoleRunner {
    private static final Logger LOGGER = LoggerFactory.getLogger(JmsConsoleRunner.class);

    private JmsConsoleRunner() {
    }

    static void runAlerts(String title) throws Exception {
        final CountDownLatch stop = new CountDownLatch(1);
        try (JmsAlertConsumer consumer = new JmsAlertConsumer()) {
            startConsoleWatcher(stop);
            System.out.println(title + " abonne au topic; tapez stop pour quitter.");
            consumeAlerts(stop, consumer);
        }
    }

    static void runIncidents() throws Exception {
        final CountDownLatch stop = new CountDownLatch(1);
        try (JmsIncidentConsumer consumer = new JmsIncidentConsumer()) {
            startConsoleWatcher(stop);
            System.out.println("Consommateur incidents abonne a la queue; tapez stop pour quitter.");
            consumeIncidents(stop, consumer);
        }
    }

    private static void consumeAlerts(CountDownLatch stop, JmsAlertConsumer consumer) throws InterruptedException {
        long retryDelay = 500L;
        while (stop.getCount() > 0L) {
            try {
                AlertMessage message = consumer.receive(250L);
                if (message != null) System.out.println(JmsMessageCodec.encodeAlert(message));
                retryDelay = 500L;
            } catch (JMSException ex) {
                LOGGER.warn("Flux d'alertes interrompu; nouvelle tentative dans {} ms.", retryDelay, ex);
                if (stop.await(retryDelay, TimeUnit.MILLISECONDS)) break;
                retryDelay = Math.min(30000L, retryDelay * 2L);
            }
        }
    }

    private static void consumeIncidents(CountDownLatch stop, JmsIncidentConsumer consumer) throws InterruptedException {
        long retryDelay = 500L;
        while (stop.getCount() > 0L) {
            try {
                IncidentMessage message = consumer.receive(250L);
                if (message != null) System.out.println(JmsMessageCodec.encodeIncident(message));
                retryDelay = 500L;
            } catch (JMSException ex) {
                LOGGER.warn("File d'incidents interrompue; nouvelle tentative dans {} ms.", retryDelay, ex);
                if (stop.await(retryDelay, TimeUnit.MILLISECONDS)) break;
                retryDelay = Math.min(30000L, retryDelay * 2L);
            }
        }
    }

    private static void startConsoleWatcher(final CountDownLatch stop) {
        Thread watcher = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    BufferedReader input = new BufferedReader(new InputStreamReader(System.in));
                    String command;
                    while ((command = input.readLine()) != null) {
                        if ("stop".equalsIgnoreCase(command.trim())) {
                            stop.countDown();
                            return;
                        }
                    }
                } catch (Exception ignored) {
                    // Ctrl+C ferme le processus; le try-with-resources ferme JMS.
                }
            }
        }, "citymove-jms-console");
        watcher.setDaemon(true);
        watcher.start();
    }
}
