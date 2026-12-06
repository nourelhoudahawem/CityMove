package com.citymove.common.protocol;

import com.citymove.common.model.BusTelemetry;
import com.citymove.common.model.MotionMode;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

/**
 * Encodeur/decodeur JSON (Gson) et validateur des trames TCP du protocole CityMove.
 */
public final class TcpJsonCodec {

    private static final Gson GSON = new GsonBuilder().create();

    private TcpJsonCodec() {
    }

    public static String encodeRequest(TcpTelemetryRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("La requete TCP ne peut pas etre nulle.");
        }
        validateRequest(request);
        return GSON.toJson(request);
    }

    public static String encodeResponse(TcpResponse response) {
        if (response == null) {
            throw new IllegalArgumentException("La reponse TCP ne peut pas etre nulle.");
        }
        return GSON.toJson(response);
    }

    public static TcpTelemetryRequest decodeAndValidateRequest(String jsonLine) {
        if (isBlank(jsonLine)) {
            throw new IllegalArgumentException("Trame JSON vide.");
        }
        if (jsonLine.length() > TcpProtocol.MAX_MESSAGE_LENGTH) {
            throw new IllegalArgumentException("Trame JSON trop volumineuse.");
        }

        final TcpTelemetryRequest request;
        try {
            request = GSON.fromJson(jsonLine, TcpTelemetryRequest.class);
        } catch (JsonParseException ex) {
            throw new IllegalArgumentException("JSON invalide : " + ex.getMessage(), ex);
        }

        validateRequest(request);
        return request;
    }

    public static TcpResponse decodeResponse(String jsonLine) {
        if (isBlank(jsonLine)) {
            throw new IllegalArgumentException("Reponse JSON vide.");
        }
        if (jsonLine.length() > TcpProtocol.MAX_MESSAGE_LENGTH) {
            throw new IllegalArgumentException("Reponse JSON trop volumineuse.");
        }
        try {
            TcpResponse response = GSON.fromJson(jsonLine, TcpResponse.class);
            if (response == null || response.getType() == null) {
                throw new IllegalArgumentException("Reponse TCP incomplete.");
            }
            if (!TcpProtocol.PROTOCOL_VERSION.equals(response.getProtocolVersion())) {
                throw new IllegalArgumentException("Version de protocole TCP non supportee : " + response.getProtocolVersion());
            }
            return response;
        } catch (JsonParseException ex) {
            throw new IllegalArgumentException("Reponse JSON invalide : " + ex.getMessage(), ex);
        }
    }

    public static void validateRequest(TcpTelemetryRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Requete TCP absente.");
        }
        if (!TcpProtocol.PROTOCOL_VERSION.equals(request.getProtocolVersion())) {
            throw new IllegalArgumentException("Version de protocole TCP non supportee : " + request.getProtocolVersion());
        }
        if (request.getType() != TcpMessageType.TELEMETRY && request.getType() != TcpMessageType.HEARTBEAT) {
            throw new IllegalArgumentException("Type de requete TCP non supporte : " + request.getType());
        }
        validateTelemetry(request.getTelemetry(), request.getType());
    }

    public static void validateTelemetry(BusTelemetry telemetry, TcpMessageType messageType) {
        if (telemetry == null) {
            throw new IllegalArgumentException("Charge utile 'telemetry' manquante.");
        }
        if (isBlank(telemetry.getBusId())) {
            throw new IllegalArgumentException("Identifiant 'busId' obligatoire.");
        }
        if (telemetry.getTimestamp() <= 0L) {
            throw new IllegalArgumentException("Horodatage 'timestamp' invalide.");
        }
        MotionMode motionMode = MotionMode.fromWireValue(telemetry.getMotionMode());
        if (motionMode != null) motionMode.validateTripId(telemetry.getTripId());
        if (telemetry.getStatus() == null) {
            throw new IllegalArgumentException("Etat 'status' obligatoire.");
        }
        if (messageType == TcpMessageType.TELEMETRY) {
            if (isBlank(telemetry.getLineId())) {
                throw new IllegalArgumentException("Identifiant 'lineId' obligatoire pour une telemetrie.");
            }
            if (Double.isNaN(telemetry.getX()) || Double.isInfinite(telemetry.getX())
                    || Double.isNaN(telemetry.getY()) || Double.isInfinite(telemetry.getY())) {
                throw new IllegalArgumentException("Coordonnees (x, y) invalides.");
            }
            if (telemetry.getSpeedKmh() < 0.0 || telemetry.getSpeedKmh() > TcpProtocol.MAX_REALISTIC_SPEED_KMH
                    || Double.isNaN(telemetry.getSpeedKmh())) {
                throw new IllegalArgumentException("Vitesse 'speedKmh' hors limites : " + telemetry.getSpeedKmh());
            }
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
