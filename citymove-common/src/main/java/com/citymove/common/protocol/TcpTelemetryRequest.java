package com.citymove.common.protocol;

import com.citymove.common.model.BusTelemetry;

/**
 * Requete JSON envoyee par un simulateur de bus vers le serveur TCP.
 */
public class TcpTelemetryRequest {

    private String protocolVersion;
    private TcpMessageType type;
    private BusTelemetry telemetry;

    public TcpTelemetryRequest() {
        this.protocolVersion = TcpProtocol.PROTOCOL_VERSION;
    }

    public TcpTelemetryRequest(TcpMessageType type, BusTelemetry telemetry) {
        this.protocolVersion = TcpProtocol.PROTOCOL_VERSION;
        this.type = type;
        this.telemetry = telemetry;
    }

    public static TcpTelemetryRequest telemetry(BusTelemetry telemetry) {
        return new TcpTelemetryRequest(TcpMessageType.TELEMETRY, telemetry);
    }

    public static TcpTelemetryRequest heartbeat(BusTelemetry telemetry) {
        return new TcpTelemetryRequest(TcpMessageType.HEARTBEAT, telemetry);
    }

    public String getProtocolVersion() {
        return protocolVersion;
    }

    public void setProtocolVersion(String protocolVersion) {
        this.protocolVersion = protocolVersion;
    }

    public TcpMessageType getType() {
        return type;
    }

    public void setType(TcpMessageType type) {
        this.type = type;
    }

    public BusTelemetry getTelemetry() {
        return telemetry;
    }

    public void setTelemetry(BusTelemetry telemetry) {
        this.telemetry = telemetry;
    }
}
