package com.citymove.simulator;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import javax.swing.JFrame;
import javax.swing.JButton;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.lang.reflect.Field;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.citymove.common.model.BusState;
import com.citymove.server.repository.DataSeeder;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.server.tcp.TcpTelemetryServer;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimulatorSwingSmokeTest {
    @Test void opensAndClosesTheSimulatorWindow()throws Exception{
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(),"Pas d'environnement graphique disponible.");
        AtomicReference<Throwable> failure=new AtomicReference<Throwable>();
        SwingUtilities.invokeAndWait(()->{try{SimulatorDashboardFrame frame=new SimulatorDashboardFrame();frame.setVisible(true);assertTrue(frame.isVisible());java.lang.reflect.Method navigate=SimulatorDashboardFrame.class.getDeclaredMethod("showPage",String.class);navigate.setAccessible(true);for(String page:new String[]{"overview","configuration","controls","log"}){navigate.invoke(frame,page);assertEquals(page,field(frame,"selectedPage",String.class));}frame.dispose();assertFalse(frame.isDisplayable());}catch(Throwable ex){failure.set(ex);}});
        if(failure.get()!=null)throw new AssertionError("Échec du test Swing simulateur",failure.get());
    }

    @Test void simulatorButtonsControlARealTcpFleet() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "Pas d'environnement graphique disponible.");
        NetworkRepository repository = new NetworkRepository(); DataSeeder.seed(repository);
        TcpTelemetryServer server = new TcpTelemetryServer(repository, 0); server.start();
        AtomicReference<SimulatorDashboardFrame> frameRef = new AtomicReference<SimulatorDashboardFrame>();
        try {
            onEdt(() -> {
                SimulatorDashboardFrame frame = new SimulatorDashboardFrame(); frameRef.set(frame);
                field(frame, "host", JTextField.class).setText("127.0.0.1");
                field(frame, "port", JSpinner.class).setValue(server.getPort());
                frame.setVisible(true); field(frame, "startButton", JButton.class).doClick(); return null;
            });
            await(() -> repository.findBusById("BUS-101").get().getLastUpdated() > 0L, 3000L);
            onEdt(() -> {
                JTable table = field(frameRef.get(), "table", JTable.class); table.setRowSelectionInterval(0, 0);
                field(frameRef.get(), "delayButton", JButton.class).doClick(); return null;
            });
            await(() -> repository.findBusById("BUS-101").get().getStatus() == BusState.EN_RETARD, 3000L);

            onEdt(() -> {
                acceptDialog("Confirm breakdown", "Confirm breakdown");
                field(frameRef.get(), "breakdownButton", JButton.class).doClick(); return null;
            });
            await(() -> repository.findBusById("BUS-101").get().getStatus() == BusState.EN_PANNE, 3000L);
            onEdt(() -> { field(frameRef.get(), "restartButton", JButton.class).doClick(); return null; });
            await(() -> repository.findBusById("BUS-101").get().getStatus() == BusState.EN_SERVICE, 3000L);

            onEdt(() -> { field(frameRef.get(), "silenceButton", JButton.class).doClick(); return null; });
            Thread.sleep(250L);
            long silentTimestamp = repository.findBusById("BUS-101").get().getLastUpdated();
            Thread.sleep(200L);
            assertEquals(silentTimestamp, repository.findBusById("BUS-101").get().getLastUpdated());
            onEdt(() -> { field(frameRef.get(), "resumeTelemetryButton", JButton.class).doClick(); return null; });
            await(() -> repository.findBusById("BUS-101").get().getLastUpdated() > silentTimestamp, 3000L);

            onEdt(() -> { field(frameRef.get(), "stopButton", JButton.class).doClick(); return null; });
            await(() -> !onEdt(() -> field(frameRef.get(), "simulator", BusFleetSimulator.class).isRunning()), 3000L);
        } finally {
            SimulatorDashboardFrame frame = frameRef.get();
            if (frame != null) {
                onEdt(() -> { frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING)); return null; });
                try { await(() -> !onEdt(() -> { BusFleetSimulator active=field(frame,"simulator",BusFleetSimulator.class);return active!=null&&active.isRunning(); }),3000L); }
                catch (AssertionError ignored) { }
            }
            server.close();
        }
    }

    @Test void applicationEntryPointOpensTheDashboard() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "Pas d'environnement graphique disponible.");
        SimulatorDashboard.main(new String[0]);
        CountDownLatch shown = new CountDownLatch(1);
        javax.swing.Timer poll = new javax.swing.Timer(50, event -> {
            for (Window window : Window.getWindows()) {
                if (window instanceof JFrame && "CityMove | Bus Simulator".equals(((JFrame) window).getTitle())
                        && window.isVisible()) {
                    window.dispose();
                    shown.countDown();
                    ((javax.swing.Timer) event.getSource()).stop();
                    return;
                }
            }
        });
        SwingUtilities.invokeAndWait(poll::start);
        assertTrue(shown.await(3, TimeUnit.SECONDS), "Le point d'entrée doit afficher la fenêtre.");
    }

    private static void acceptDialog(String title, String buttonText) {
        javax.swing.Timer timer = new javax.swing.Timer(50, event -> {
            for (Window window : Window.getWindows()) {
                if (window instanceof java.awt.Dialog && window.isShowing()
                        && title.equals(((java.awt.Dialog) window).getTitle())) {
                    JButton button = findButton((java.awt.Container) window, buttonText);
                    if (button != null) {
                        ((javax.swing.Timer) event.getSource()).stop();
                        button.doClick();
                        return;
                    }
                }
            }
        });
        timer.setRepeats(true); timer.start();
    }

    private static JButton findButton(java.awt.Container root, String text) {
        for (java.awt.Component child : root.getComponents()) {
            if (child instanceof JButton && text.equals(((JButton) child).getText())) {
                return (JButton) child;
            }
            if (child instanceof java.awt.Container) {
                JButton found = findButton((java.awt.Container) child, text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T> T field(Object target, String name, Class<T> type) throws Exception {
        Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); return type.cast(field.get(target));
    }

    private static <T> T onEdt(Callable<T> task) throws Exception {
        AtomicReference<T> result = new AtomicReference<T>(); AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
        SwingUtilities.invokeAndWait(() -> { try { result.set(task.call()); } catch (Throwable ex) { failure.set(ex); } });
        if (failure.get() != null) throw new AssertionError(failure.get()); return result.get();
    }

    private interface Check { boolean ready() throws Exception; }
    private static void await(Check check, long timeoutMillis) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (System.nanoTime() < deadline) { if (check.ready()) return; Thread.sleep(25L); }
        throw new AssertionError("Délai dépassé pour l'action Swing.");
    }
}
