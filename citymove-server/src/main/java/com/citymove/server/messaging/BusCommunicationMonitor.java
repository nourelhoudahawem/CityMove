package com.citymove.server.messaging;

import com.citymove.common.config.AppConfig;
import com.citymove.common.model.Bus;
import com.citymove.server.repository.NetworkRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Detecte les bus qui n'ont plus transmis de telemetrie. */
public final class BusCommunicationMonitor implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger(BusCommunicationMonitor.class);

    private final NetworkRepository repository;
    private final NetworkEventService eventService;
    private final long timeoutMillis;
    private final long checkIntervalMillis;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    public BusCommunicationMonitor(NetworkRepository repository, NetworkEventService eventService) {
        this(repository, eventService, AppConfig.BUS_COMMUNICATION_TIMEOUT_MS,
                AppConfig.BUS_COMMUNICATION_CHECK_INTERVAL_MS);
    }

    public BusCommunicationMonitor(NetworkRepository repository, NetworkEventService eventService,
                                   long timeoutMillis) {
        this(repository, eventService, timeoutMillis, AppConfig.BUS_COMMUNICATION_CHECK_INTERVAL_MS);
    }

    public BusCommunicationMonitor(NetworkRepository repository, NetworkEventService eventService,
                                   long timeoutMillis, long checkIntervalMillis) {
        if (repository == null || eventService == null || timeoutMillis <= 0L || checkIntervalMillis <= 0L) {
            throw new IllegalArgumentException("Depot, service d'evenements et delai positif obligatoires.");
        }
        this.repository = repository;
        this.eventService = eventService;
        this.timeoutMillis = timeoutMillis;
        this.checkIntervalMillis = checkIntervalMillis;
    }

    public void start() {
        scheduler.scheduleAtFixedRate(new Runnable() {
            @Override
            public void run() {
                checkForLostBuses();
            }
        }, checkIntervalMillis, checkIntervalMillis, TimeUnit.MILLISECONDS);
    }

    /** Visible pour les tests : applique une seule verification. */
    public void checkForLostBuses() {
        long staleBefore = System.currentTimeMillis() - timeoutMillis;
        List<Bus> buses = repository.findAllBuses();
        for (Bus bus : buses) {
            Optional<Bus> offline = repository.markBusOfflineIfStale(bus.getId(), staleBefore);
            if (offline.isPresent()) {
                LOGGER.warn("Aucune telemetrie recente pour le bus {}.", bus.getId());
                eventService.onStatusChanged(bus, offline.get());
            }
        }
    }

    @Override
    public void close() {
        scheduler.shutdownNow();
    }
}
