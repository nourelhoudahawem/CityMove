package com.citymove.server.tcp;

import com.citymove.common.model.Bus;
import com.citymove.common.model.BusTelemetry;
import com.citymove.common.protocol.TcpJsonCodec;
import com.citymove.common.protocol.TcpMessageType;
import com.citymove.common.protocol.TcpProtocol;
import com.citymove.common.protocol.TcpResponse;
import com.citymove.common.protocol.TcpTelemetryRequest;
import com.citymove.server.repository.NetworkRepository;
import com.citymove.server.messaging.NetworkEventService;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;
import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;

/** Serveur TCP recevant les telemetries JSON des bus. */
public class TcpTelemetryServer implements AutoCloseable {

    private final NetworkRepository repository;
    private final int port;
    private final NetworkEventService eventService;
    private final String bindAddress;
    private volatile boolean running;
    private ServerSocket serverSocket;
    private ExecutorService clientPool;
    private Thread acceptThread;
    private final Set<Socket> activeClients = Collections.newSetFromMap(
            new ConcurrentHashMap<Socket, Boolean>());

    public TcpTelemetryServer(NetworkRepository repository, int port) {
        this(repository, port, null);
    }

    public TcpTelemetryServer(NetworkRepository repository, int port, NetworkEventService eventService) {
        this(repository, port, eventService, com.citymove.common.config.AppConfig.tcpServerBindAddress());
    }

    public TcpTelemetryServer(NetworkRepository repository, int port, NetworkEventService eventService,
                              String bindAddress) {
        if (repository == null) {
            throw new IllegalArgumentException("Le depot reseau est obligatoire.");
        }
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("Port TCP invalide : " + port);
        }
        this.repository = repository;
        this.port = port;
        this.eventService = eventService;
        if (bindAddress == null || bindAddress.trim().isEmpty()) {
            throw new IllegalArgumentException("Adresse d'écoute TCP obligatoire.");
        }
        this.bindAddress = bindAddress.trim();
    }

    /** Demarre le serveur en arriere-plan. Le port 0 demande un port libre au systeme. */
    public synchronized void start() throws IOException {
        if (running) {
            throw new IllegalStateException("Le serveur TCP est deja demarre.");
        }
        if (serverSocket != null) {
            throw new IllegalStateException("Le serveur TCP a deja ete arrete.");
        }

        ServerSocket socket = new ServerSocket();
        socket.setReuseAddress(true);
        try {
            socket.bind(new InetSocketAddress(InetAddress.getByName(bindAddress), port));
        } catch (IOException ex) {
            closeQuietly(socket);
            throw new IOException("Adresse d'écoute TCP invalide ou indisponible : " + bindAddress, ex);
        }
        serverSocket = socket;
        clientPool = new ThreadPoolExecutor(TcpProtocol.SERVER_THREAD_POOL_SIZE,
                TcpProtocol.SERVER_THREAD_POOL_SIZE, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<Runnable>(TcpProtocol.MAX_QUEUED_CLIENTS));
        running = true;
        acceptThread = new Thread(new Runnable() {
            @Override
            public void run() {
                acceptClients();
            }
        }, "citymove-tcp-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    public int getPort() {
        if (serverSocket == null) {
            throw new IllegalStateException("Le serveur TCP n'est pas demarre.");
        }
        return serverSocket.getLocalPort();
    }

    public InetAddress getBoundAddress() {
        if (serverSocket == null) throw new IllegalStateException("Le serveur TCP n'est pas demarre.");
        return serverSocket.getInetAddress();
    }

    private void acceptClients() {
        while (running) {
            try {
                final Socket client = serverSocket.accept();
                client.setSoTimeout(TcpProtocol.SOCKET_TIMEOUT_MS);
                activeClients.add(client);
                try {
                    clientPool.execute(new Runnable() {
                        @Override
                        public void run() { handleClient(client); }
                    });
                } catch (RejectedExecutionException ex) {
                    // File bornée pleine ou arrêt simultané : rejeter uniquement ce client.
                    activeClients.remove(client);
                    closeQuietly(client);
                }
            } catch (SocketException ex) {
                if (running) {
                    running = false;
                }
            } catch (IOException ex) {
                if (running) {
                    running = false;
                }
            }
        }
    }

    private void handleClient(Socket client) {
        try (Socket socket = client;
             BufferedReader reader = new BufferedReader(new InputStreamReader(
                     socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                     socket.getOutputStream(), StandardCharsets.UTF_8))) {
            while (true) {
                String line;
                try {
                    line = readBoundedLine(reader);
                } catch (FrameTooLongException ex) {
                    writeResponse(writer, TcpResponse.error(null, "Trame JSON trop volumineuse."));
                    break;
                }
                if (line == null) {
                    break;
                }
                TcpResponse response;
                try {
                    TcpTelemetryRequest request = TcpJsonCodec.decodeAndValidateRequest(line);
                    response = process(request);
                } catch (IllegalArgumentException ex) {
                    response = TcpResponse.error(null, ex.getMessage());
                }
                writeResponse(writer, response);
            }
        } catch (IOException ignored) {
            // Une deconnexion ou un timeout ne doit pas arreter les autres clients.
        } finally {
            activeClients.remove(client);
        }
    }

    private TcpResponse process(TcpTelemetryRequest request) {
        BusTelemetry telemetry = request.getTelemetry();
        Optional<Bus> previous = repository.findBusById(telemetry.getBusId());
        if (!previous.isPresent()) {
            return TcpResponse.error(telemetry.getBusId(), "Bus inconnu : " + telemetry.getBusId());
        }
        Optional<Bus> updated = repository.applyTelemetry(telemetry, request.getType());
        if (!updated.isPresent()) {
            return TcpResponse.error(telemetry.getBusId(),
                    "Télémétrie obsolète ou relation ligne/station invalide.");
        }
        if (eventService != null && previous.isPresent()) {
            eventService.onStatusChanged(previous.get(), updated.get());
        }
        return TcpResponse.ack(telemetry.getBusId(), "Telemetrie recue.");
    }

    private static String readBoundedLine(BufferedReader reader) throws IOException {
        StringBuilder line = new StringBuilder();
        int value;
        while ((value = reader.read()) != -1) {
            if (value == '\n') {
                return line.toString();
            }
            if (value != '\r') {
                if (line.length() >= TcpProtocol.MAX_MESSAGE_LENGTH) {
                    throw new FrameTooLongException();
                }
                line.append((char) value);
            }
        }
        return line.length() == 0 ? null : line.toString();
    }

    private static void writeResponse(BufferedWriter writer, TcpResponse response) throws IOException {
        writer.write(TcpJsonCodec.encodeResponse(response));
        writer.newLine();
        writer.flush();
    }

    @Override
    public synchronized void close() {
        running = false;
        closeQuietly(serverSocket);
        for (Socket client : activeClients) closeQuietly(client);
        activeClients.clear();
        if (clientPool != null) {
            clientPool.shutdownNow();
        }
        if (acceptThread != null && acceptThread != Thread.currentThread()) {
            try {
                acceptThread.join(1000L);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static void closeQuietly(ServerSocket socket) {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Deja ferme ou fermeture en cours.
            }
        }
    }

    private static void closeQuietly(Socket socket) {
        if (socket != null) {
            try { socket.close(); } catch (IOException ignored) { }
        }
    }

    private static final class FrameTooLongException extends IOException {
        private static final long serialVersionUID = 1L;
    }
}
