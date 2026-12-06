package com.citymove.clients.passenger;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.net.ServerSocket;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PassengerOfflineStartupTest {
    @Test
    void failedReconnectRetainsLastSnapshotAndNextSuccessRefreshesIt() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "Pas d'environnement graphique disponible.");
        AtomicInteger attempts = new AtomicInteger();
        PassengerDashboardFrame.ConnectionLoader loader = () -> {
            int attempt = attempts.incrementAndGet();
            if (attempt == 2) throw new java.io.IOException("temporary CORBA failure");
            String stationName = attempt == 1 ? "Cached Station" : "Updated Station";
            com.citymove.corba.LineDTO line = new com.citymove.corba.LineDTO("L1", "Line 1", "#1769AA", new String[]{"S1"});
            com.citymove.corba.StationDTO station = new com.citymove.corba.StationDTO("S1", stationName, 10, 20);
            return new PassengerDashboardFrame.NetworkSnapshot(null, null,
                    new com.citymove.corba.LineDTO[]{line}, Collections.singletonList(station),
                    Collections.emptyList(), new LinkedHashMap<String, java.util.List<com.citymove.corba.EtaDTO>>());
        };
        AtomicReference<PassengerDashboardFrame> frameRef = new AtomicReference<PassengerDashboardFrame>();
        SwingUtilities.invokeAndWait(() -> {
            PassengerDashboardFrame frame = new PassengerDashboardFrame("127.0.0.1", 1, loader);
            frameRef.set(frame);
            frame.setVisible(true);
            frame.connect();
        });
        PassengerDashboardFrame frame = frameRef.get();
        await(() -> "Cached Station".equals(readStationName(frame)));

        SwingUtilities.invokeAndWait(frame::connect);
        await(() -> readErrorBanner(frame));
        assertEquals("Cached Station", readStationName(frame), "L'échec de reconnexion doit conserver la dernière station reçue.");
        assertEquals(1, readStationCount(frame));

        SwingUtilities.invokeAndWait(frame::connect);
        await(() -> "Updated Station".equals(readStationName(frame)) && !readErrorBanner(frame));
        assertEquals(3, attempts.get(), "La reconnexion réussie doit relire et appliquer le snapshot.");
        close(frame);
    }

    @Test
    void missingOrbFinishesWithUnavailableStateWithoutBlockingEdtAndCanClose() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "Pas d'environnement graphique disponible.");
        int unusedPort;
        try (ServerSocket probe = new ServerSocket(0)) { unusedPort = probe.getLocalPort(); }
        AtomicReference<PassengerDashboardFrame> frameRef = new AtomicReference<PassengerDashboardFrame>();
        SwingUtilities.invokeAndWait(() -> {
            PassengerDashboardFrame frame = new PassengerDashboardFrame("127.0.0.1", unusedPort);
            frameRef.set(frame);
            frame.setVisible(true);
            long started = System.nanoTime();
            frame.connect();
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) < 500L,
                    "connect() doit rendre la main rapidement sur l'EDT.");
        });
        PassengerDashboardFrame frame = frameRef.get();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (System.nanoTime() < deadline && !readErrorBanner(frame)) Thread.sleep(25L);
        assertTrue(readErrorBanner(frame), "L'échec CORBA doit afficher le bandeau d'indisponibilité.");
        String status = readStatus(frame);
        assertTrue(status.contains("unavailable"), "Le statut doit expliquer l'indisponibilité.");
        assertFalse(status.contains("Loading"), "Le chargement ne doit pas rester bloqué.");

        close(frame);
    }

    private static void await(CheckedCondition condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline && !condition.value()) Thread.sleep(25L);
        assertTrue(condition.value(), "L'état Passenger attendu n'est pas arrivé à temps.");
    }

    private static void close(PassengerDashboardFrame frame) throws Exception {
        SwingUtilities.invokeAndWait(frame::closeForTesting);
        long closeDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < closeDeadline && frame.isDisplayable()) Thread.sleep(25L);
        assertFalse(frame.isDisplayable(), "La fenêtre doit se fermer proprement.");
    }

    private static boolean readErrorBanner(PassengerDashboardFrame frame) throws Exception {
        AtomicReference<Boolean> result = new AtomicReference<Boolean>();
        SwingUtilities.invokeAndWait(() -> result.set(frame.hasErrorBannerForTesting()));
        return result.get();
    }

    private static String readStatus(PassengerDashboardFrame frame) throws Exception {
        AtomicReference<String> result = new AtomicReference<String>();
        SwingUtilities.invokeAndWait(() -> result.set(frame.getLiveStatusForTesting()));
        return result.get();
    }

    private static String readStationName(PassengerDashboardFrame frame) throws Exception {
        AtomicReference<String> result = new AtomicReference<String>();
        SwingUtilities.invokeAndWait(() -> result.set(frame.getFirstStationNameForTesting()));
        return result.get();
    }

    private static int readStationCount(PassengerDashboardFrame frame) throws Exception {
        AtomicReference<Integer> result = new AtomicReference<Integer>();
        SwingUtilities.invokeAndWait(() -> result.set(frame.getStationCountForTesting()));
        return result.get();
    }

    private interface CheckedCondition { boolean value() throws Exception; }
}
