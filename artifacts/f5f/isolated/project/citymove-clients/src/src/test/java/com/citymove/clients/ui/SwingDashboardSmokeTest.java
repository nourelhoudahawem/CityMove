package com.citymove.clients.ui;

import com.citymove.common.messaging.JmsAlertConsumer;
import com.citymove.clients.admin.AdminDashboardFrame;
import com.citymove.clients.control.ControlDashboardFrame;
import com.citymove.clients.passenger.PassengerDashboardFrame;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import javax.swing.JButton;
import javax.swing.AbstractButton;
import javax.swing.JTabbedPane;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowEvent;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Vérifie le cycle de vie des fenêtres lorsqu'un environnement graphique est disponible. */
class SwingDashboardSmokeTest {
    @Test
    void alertConsumerCanBePreparedOnEdtWithoutConnectingToBroker() throws Exception {
        FutureTask<JmsAlertConsumer> preparation = new FutureTask<JmsAlertConsumer>(JmsAlertConsumer::new);
        SwingUtilities.invokeLater(preparation);
        try (JmsAlertConsumer ignored = preparation.get(1L, TimeUnit.SECONDS)) {
        }
    }

    @Test
    void dashboardsCanOpenAndCloseWithoutConnecting() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "Pas d'environnement graphique disponible.");
        AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                AdminDashboardFrame admin = new AdminDashboardFrame();
                ControlDashboardFrame control = new ControlDashboardFrame();
                PassengerDashboardFrame passenger = new PassengerDashboardFrame();
                admin.setVisible(true); control.setVisible(true); passenger.setVisible(true);
                assertTrue(admin.isVisible() && control.isVisible() && passenger.isVisible());
                admin.dispose(); control.dispose(); passenger.dispose();
                assertFalse(admin.isDisplayable());
                assertFalse(control.isDisplayable());
                assertFalse(passenger.isDisplayable());
            } catch (Throwable ex) { failure.set(ex); }
        });
        if (failure.get() != null) throw new AssertionError("Échec du smoke test Swing", failure.get());
    }

    @Test
    void dashboardNavigationButtonsSelectTheirPages() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "Pas d'environnement graphique disponible.");
        AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
        SwingUtilities.invokeAndWait(() -> {
            AdminDashboardFrame admin = new AdminDashboardFrame();
            ControlDashboardFrame control = new ControlDashboardFrame();
            PassengerDashboardFrame passenger = new PassengerDashboardFrame();
            try {
                admin.setVisible(true); control.setVisible(true); passenger.setVisible(true);
                clickContaining(admin, "Overview");
                assertTrue("overview".equals(admin.getCurrentPageId()), "Admin doit ouvrir Overview.");
                clickContaining(admin, "Bus Management");
                assertTrue("buses".equals(admin.getCurrentPageId()), "Admin doit ouvrir Bus Management.");
                clickContaining(admin, "Line Management");
                assertTrue("lines".equals(admin.getCurrentPageId()), "Admin doit ouvrir Line Management.");
                clickContaining(admin, "Station Management");
                assertTrue("stations".equals(admin.getCurrentPageId()), "Admin doit ouvrir Station Management.");
                clickContaining(admin, "Scheduled Trips");
                assertTrue("trips".equals(admin.getCurrentPageId()), "Admin doit ouvrir Scheduled Trips.");
                clickContaining(control, "Network Map");
                assertTrue("map".equals(control.getCurrentPageId()), "Control doit ouvrir Network Map.");
                clickContaining(control, "Fleet");
                assertTrue("fleet".equals(control.getCurrentPageId()), "Control doit ouvrir Fleet.");
                clickContaining(control, "Incidents");
                assertTrue("incidents".equals(control.getCurrentPageId()), "Control doit ouvrir Incidents.");
                clickContaining(control, "Lines");
                assertTrue("lines".equals(control.getCurrentPageId()), "Control doit ouvrir Lines.");
                assertTrue("home".equals(passenger.getCurrentPageId()), "Passenger doit ouvrir Home.");
                clickContaining(passenger, "Bus Lines");
                assertTrue("lines".equals(passenger.getCurrentPageId()), "Passenger doit ouvrir Bus Lines.");
                clickContaining(passenger, "Stations");
                assertTrue("stations".equals(passenger.getCurrentPageId()), "Passenger doit ouvrir Stations.");
                clickContaining(passenger, "Planning");
                assertTrue("planning".equals(passenger.getCurrentPageId()), "Passenger doit ouvrir Planning.");
                clickContaining(passenger, "Network Map");
                assertTrue("map".equals(passenger.getCurrentPageId()), "Passenger doit ouvrir Network Map.");
            } catch (Throwable ex) { failure.set(ex); }
            finally { admin.dispose(); control.dispose(); passenger.dispose(); }
        });
        if (failure.get() != null) throw new AssertionError("Échec de la navigation Swing", failure.get());
    }

    @Test
    void dashboardWindowClosingRunsTheirCloseHandlers() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "Pas d'environnement graphique disponible.");
        AtomicReference<AdminDashboardFrame> admin = new AtomicReference<AdminDashboardFrame>();
        AtomicReference<ControlDashboardFrame> control = new AtomicReference<ControlDashboardFrame>();
        AtomicReference<PassengerDashboardFrame> passenger = new AtomicReference<PassengerDashboardFrame>();
        SwingUtilities.invokeAndWait(() -> {
            admin.set(new AdminDashboardFrame());
            control.set(new ControlDashboardFrame());
            passenger.set(new PassengerDashboardFrame());
            admin.get().setVisible(true); control.get().setVisible(true); passenger.get().setVisible(true);
            admin.get().dispatchEvent(new WindowEvent(admin.get(), WindowEvent.WINDOW_CLOSING));
            control.get().dispatchEvent(new WindowEvent(control.get(), WindowEvent.WINDOW_CLOSING));
            passenger.get().dispatchEvent(new WindowEvent(passenger.get(), WindowEvent.WINDOW_CLOSING));
        });
        long deadline = System.currentTimeMillis() + 5000L;
        while (System.currentTimeMillis() < deadline
                && (admin.get().isDisplayable() || control.get().isDisplayable() || passenger.get().isDisplayable())) {
            Thread.sleep(25L);
        }
        assertFalse(admin.get().isDisplayable(), "Admin doit se fermer via son gestionnaire de fenêtre.");
        assertFalse(control.get().isDisplayable(), "Control doit se fermer via son gestionnaire de fenêtre.");
        assertFalse(passenger.get().isDisplayable(), "Passenger doit se fermer via son gestionnaire de fenêtre.");
    }

    private static void clickContaining(Container root, String text) {
        AbstractButton button = findButton(root, text);
        assertTrue(button != null, "Bouton absent : " + text);
        button.doClick();
    }

    private static AbstractButton findButton(Container root, String text) {
        for (Component child : root.getComponents()) {
            if (child instanceof AbstractButton && ((AbstractButton) child).getText() != null
                    && ((AbstractButton) child).getText().contains(text)) return (AbstractButton) child;
            if (child instanceof Container) {
                AbstractButton match = findButton((Container) child, text);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static <T> T find(Container root, Class<T> type) {
        for (Component child : root.getComponents()) {
            if (type.isInstance(child)) return type.cast(child);
            if (child instanceof Container) {
                T match = find((Container) child, type);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static boolean containsVisibleText(Container root, String text) {
        for (Component child : root.getComponents()) {
            if (child instanceof javax.swing.JLabel && text.equals(((javax.swing.JLabel) child).getText())
                    && child.isShowing()) return true;
            if (child instanceof Container && containsVisibleText((Container) child, text)) return true;
        }
        return false;
    }
}
