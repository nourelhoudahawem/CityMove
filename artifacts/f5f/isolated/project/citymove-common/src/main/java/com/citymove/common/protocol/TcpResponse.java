package com.citymove.common.protocol;

/**
 * Reponse JSON renvoyee par le serveur TCP apres traitement d'une trame.
 */
public class TcpResponse {

    private String protocolVersion;
    private TcpMessageType type;
    private boolean success;
    private String busId;
    private String message;
    private long timestamp;

    public TcpResponse() {
        this.protocolVersion = TcpProtocol.PROTOCOL_VERSION;
    }

    public TcpResponse(TcpMessageType type, boolean success, String busId, String message, long timestamp) {
        this.protocolVersion = TcpProtocol.PROTOCOL_VERSION;
        this.type = type;
        this.success = success;
        this.busId = busId;
        this.message = message;
        this.timestamp = timestamp;
    }

    public static TcpResponse ack(String busId, String message) {
        return new TcpResponse(TcpMessageType.ACK, true, busId, message, System.currentTimeMillis());
    }

    public static TcpResponse error(String busId, String message) {
        return new TcpResponse(TcpMessageType.ERROR, false, busId, message, System.currentTimeMillis());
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

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getBusId() {
        return busId;
    }

    public void setBusId(String busId) {
        this.busId = busId;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}
