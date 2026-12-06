package com.citymove.common.protocol;

/**
 * Types de messages echanges sur le canal TCP entre simulateurs et serveur central.
 */
public enum TcpMessageType {
    TELEMETRY,
    HEARTBEAT,
    ACK,
    ERROR
}
