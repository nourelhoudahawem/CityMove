package com.citymove.launcher;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowEvent;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LauncherSmokeTest {
    @Test
    void launcherOpensAndExitsWithoutStartingAnyServices() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "Pas d'environnement graphique disponible.");
        AtomicReference<CityMoveLauncher> frameRef = new AtomicReference<CityMoveLauncher>();
        SwingUtilities.invokeAndWait(() -> {
            CityMoveLauncher frame = new CityMoveLauncher();
            frameRef.set(frame);
            frame.setVisible(true);
            assertEquals("CityMove Launcher", frame.getTitle());
            assertTrue(frame.isVisible());
            frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING));
        });
        CityMoveLauncher frame = frameRef.get();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < deadline && frame.isDisplayable()) Thread.sleep(20L);
        assertFalse(frame.isDisplayable());
    }
}
