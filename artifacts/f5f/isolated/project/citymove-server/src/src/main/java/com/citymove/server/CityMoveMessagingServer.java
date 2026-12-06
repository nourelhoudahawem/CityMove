package com.citymove.server;

import com.citymove.common.config.AppConfig;
import com.citymove.server.messaging.AlertPublicationService;
import com.citymove.server.messaging.BusCommunicationMonitor;
import com.citymove.server.messaging.IncidentPublicationService;
import com.citymove.server.messaging.JmsAlertProducer;
import com.citymove.server.messaging.JmsIncidentProducer;
import com.citymove.server.messaging.NetworkEventService;
import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.server.tcp.TcpTelemetryServer;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.CountDownLatch;

/** Demarre le recepteur TCP, la detection de pertes de telemetrie et la publication JMS. */
public final class CityMoveMessagingServer {

    private CityMoveMessagingServer() {
    }

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : AppConfig.TCP_SERVER_PORT;
        NetworkRepository repository = new NetworkRepository();
        DataSeeder.seedIfEmpty(repository);
        final CountDownLatch stop = new CountDownLatch(1);

        try (JmsAlertProducer alertProducer = new JmsAlertProducer();
             JmsIncidentProducer incidentProducer = new JmsIncidentProducer()) {
            NetworkEventService eventService = new NetworkEventService(
                    new AlertPublicationService(repository, alertProducer),
                    new IncidentPublicationService(repository, incidentProducer));
            try (BusCommunicationMonitor monitor = new BusCommunicationMonitor(repository, eventService);
                 TcpTelemetryServer tcp = new TcpTelemetryServer(repository, port, eventService)) {
                monitor.start();
                tcp.start();
                System.out.println("READY TCP port=" + tcp.getPort());
                System.out.println("Tapez stop pour arreter proprement le serveur.");
                System.out.flush();
                watchConsole(stop);
                Thread shutdownHook = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        stop.countDown();
                    }
                }, "citymove-messaging-shutdown");
                Runtime.getRuntime().addShutdownHook(shutdownHook);
                stop.await();
            }
        }
    }

    private static void watchConsole(final CountDownLatch stop) {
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
                    // Ctrl+C declenche l'arret JVM et ferme les ressources try-with-resources.
                }
            }
        }, "citymove-server-console");
        watcher.setDaemon(true);
        watcher.start();
    }
}
