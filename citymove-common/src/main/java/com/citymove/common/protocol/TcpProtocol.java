package com.citymove.common.protocol;

/**
 * Constantes du protocole TCP texte/JSON (une trame JSON par ligne).
 */
public final class TcpProtocol {

    public static final String PROTOCOL_VERSION = "1.0";
    public static final int SOCKET_TIMEOUT_MS = 15000;
    public static final int SERVER_THREAD_POOL_SIZE = 16;
    public static final int MAX_QUEUED_CLIENTS = 64;
    public static final int MAX_MESSAGE_LENGTH = 8192;
    public static final double MAX_REALISTIC_SPEED_KMH = 150.0;

    private TcpProtocol() {
    }
}
