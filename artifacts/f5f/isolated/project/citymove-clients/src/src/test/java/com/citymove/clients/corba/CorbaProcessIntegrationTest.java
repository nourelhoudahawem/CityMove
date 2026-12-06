package com.citymove.clients.corba;

import com.citymove.server.corba.CityMoveCorbaServer;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Verification CORBA de bout en bout avec ORBD, serveur et client dans des JVM separees. */
class CorbaProcessIntegrationTest {

    @Test
    void shouldResolveServicesCallRemotelyAndRestartServer() throws Exception {
        int namingPort = findFreePort();
        int activationPort = findFreePort();
        String host = "127.0.0.1";
        Process nameService = null;
        ManagedProcess server = null;
        try {
            nameService = new ProcessBuilder(orbdExecutable(), "-port", String.valueOf(activationPort),
                    "-ORBInitialPort", String.valueOf(namingPort),
                    "-ORBInitialHost", host).redirectErrorStream(true).start();
            waitForNameService(host, namingPort, nameService);

            server = startServer(host, namingPort);
            assertReady(server);
            runAndCheckClient(host, namingPort);
            runAndCheckScheduledTripClient(host, namingPort);
            stopServer(server);
            server = null;

            server = startServer(host, namingPort);
            assertReady(server);
            runAndCheckClient(host, namingPort);
            runAndCheckScheduledTripClient(host, namingPort);
            stopServer(server);
            server = null;
        } finally {
            if (server != null) {
                stopServer(server);
            }
            stopProcess(nameService);
        }
    }

    private static ManagedProcess startServer(String host, int port) throws Exception {
        return startManagedProcess(Arrays.asList(javaExecutable(), "-cp", processClassPath(),
                CityMoveCorbaServer.class.getName(), host, String.valueOf(port)));
    }

    private static void assertReady(ManagedProcess server) throws Exception {
        String line = server.output.poll(15, TimeUnit.SECONDS);
        if (line == null || !line.startsWith("READY ")) {
            fail("CORBA server did not start. Output: " + server.log());
        }
    }

    private static void runAndCheckClient(String host, int port) throws Exception {
        ManagedProcess client = startManagedProcess(Arrays.asList(javaExecutable(), "-cp", processClassPath(),
                "com.citymove.clients.corba.CorbaDemoClient", host, String.valueOf(port)));
        boolean exited = client.process.waitFor(20, TimeUnit.SECONDS);
        if (!exited) {
            client.process.destroyForcibly();
            fail("CORBA client timed out. Output: " + client.log());
        }
        String output = client.log();
        assertEquals(0, client.process.exitValue(), output);
        assertTrue(output.contains("REMOTE admin buses=6"), output);
        assertTrue(output.contains("REMOTE admin created=BUS-REMOTE-"), output);
        assertTrue(output.contains("REMOTE passenger lines=4"), output);
        assertTrue(output.contains("REMOTE control fleet=7"), output);
        assertTrue(output.contains("EXPECTED_ERROR"), output);
    }

    private static void runAndCheckScheduledTripClient(String host, int port) throws Exception {
        ManagedProcess client = startManagedProcess(Arrays.asList(javaExecutable(), "-cp", processClassPath(),
                ScheduledTripCorbaProbe.class.getName(), host, String.valueOf(port)));
        boolean exited = client.process.waitFor(20, TimeUnit.SECONDS);
        if (!exited) {
            client.process.destroyForcibly();
            fail("Scheduled trip CORBA probe timed out. Output: " + client.log());
        }
        String output = client.log();
        assertEquals(0, client.process.exitValue(), output);
        assertTrue(output.contains("REMOTE schedule CRUD and Passenger read round trip=OK"), output);
    }

    private static void stopServer(ManagedProcess server) throws Exception {
        if (server.process.isAlive()) {
            server.process.getOutputStream().write("stop\n".getBytes(StandardCharsets.UTF_8));
            server.process.getOutputStream().flush();
            if (!server.process.waitFor(10, TimeUnit.SECONDS)) {
                server.process.destroyForcibly();
                fail("CORBA server did not stop cleanly. Output: " + server.log());
            }
        }
        assertEquals(0, server.process.exitValue(), server.log());
    }

    private static void waitForNameService(String host, int port, Process process) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        Throwable lastFailure = null;
        while (System.nanoTime() < deadline && process.isAlive()) {
            org.omg.CORBA.ORB orb = null;
            try {
                orb = org.omg.CORBA.ORB.init(new String[]{"-ORBInitialHost", host,
                        "-ORBInitialPort", String.valueOf(port)}, null);
                assertNotNull(orb.resolve_initial_references("NameService"));
                return;
            } catch (Exception ex) {
                lastFailure = ex;
                Thread.sleep(100L);
            } finally {
                if (orb != null) {
                    orb.destroy();
                }
            }
        }
        fail("ORBD did not start. Last error: " + lastFailure);
    }

    private static ManagedProcess startManagedProcess(java.util.List<String> command) throws Exception {
        return new ManagedProcess(new ProcessBuilder(command).redirectErrorStream(true).start());
    }

    private static String processClassPath() {
        StringBuilder result = new StringBuilder();
        appendPath(result, new File("citymove-common/target/classes"));
        appendPath(result, new File("citymove-server/target/classes"));
        appendPath(result, new File("citymove-server/target/test-classes"));
        appendPath(result, new File("citymove-clients/target/classes"));
        String surefireClassPath = System.getProperty("surefire.test.class.path");
        String runtimeClassPath = System.getProperty("java.class.path");
        String dependencies = surefireClassPath == null ? runtimeClassPath : surefireClassPath;
        if (dependencies != null && !dependencies.isEmpty()) {
            result.append(File.pathSeparator).append(dependencies);
        }
        return result.toString();
    }

    private static void appendPath(StringBuilder classPath, File path) {
        if (classPath.length() > 0) {
            classPath.append(File.pathSeparator);
        }
        classPath.append(path.getAbsolutePath());
    }

    private static int findFreePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static String javaExecutable() {
        return jdkBinTool("java.exe");
    }

    private static String orbdExecutable() {
        return jdkBinTool("orbd.exe");
    }

    private static String jdkBinTool(String executable) {
        File directory = new File(System.getProperty("java.home"));
        while (directory != null) {
            File candidate = new File(new File(directory, "bin"), executable);
            if (candidate.isFile()) {
                return candidate.getAbsolutePath();
            }
            directory = directory.getParentFile();
        }
        throw new IllegalStateException("JDK executable not found: " + executable);
    }

    private static void stopProcess(Process process) throws InterruptedException {
        if (process != null && process.isAlive()) {
            process.destroy();
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        }
    }

    private static final class ManagedProcess {
        private final Process process;
        private final LinkedBlockingQueue<String> output = new LinkedBlockingQueue<String>();
        private final StringBuilder lines = new StringBuilder();

        private ManagedProcess(Process process) {
            this.process = process;
            Thread reader = new Thread(new Runnable() {
                @Override
                public void run() {
                    try (BufferedReader input = new BufferedReader(new InputStreamReader(
                            ManagedProcess.this.process.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = input.readLine()) != null) {
                            synchronized (lines) {
                                lines.append(line).append('\n');
                            }
                            output.offer(line);
                        }
                    } catch (Exception ignored) {
                        // Le processus enfant peut fermer sa sortie pendant l'arret.
                    }
                }
            }, "citymove-child-output");
            reader.setDaemon(true);
            reader.start();
        }

        private String log() {
            synchronized (lines) {
                return lines.toString();
            }
        }
    }
}
