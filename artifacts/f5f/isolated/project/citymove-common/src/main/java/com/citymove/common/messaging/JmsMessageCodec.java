package com.citymove.common.messaging;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

/** Serialisation JSON des messages envoyes sur les destinations JMS. */
public final class JmsMessageCodec {

    private static final Gson GSON = new GsonBuilder().create();

    private JmsMessageCodec() {
    }

    public static String encodeAlert(AlertMessage message) {
        if (message == null || isBlank(message.getId()) || isBlank(message.getBusId())) {
            throw new IllegalArgumentException("Le message d'alerte doit contenir un id et un busId.");
        }
        return GSON.toJson(message);
    }

    public static AlertMessage decodeAlert(String json) {
        AlertMessage message = decode(json, AlertMessage.class);
        if (message == null || isBlank(message.getId()) || isBlank(message.getBusId())) {
            throw new IllegalArgumentException("Le JSON d'alerte est incomplet.");
        }
        return message;
    }

    public static String encodeIncident(IncidentMessage message) {
        if (message == null || isBlank(message.getId()) || isBlank(message.getBusId())) {
            throw new IllegalArgumentException("Le message d'incident doit contenir un id et un busId.");
        }
        return GSON.toJson(message);
    }

    public static IncidentMessage decodeIncident(String json) {
        IncidentMessage message = decode(json, IncidentMessage.class);
        if (message == null || isBlank(message.getId()) || isBlank(message.getBusId())) {
            throw new IllegalArgumentException("Le JSON d'incident est incomplet.");
        }
        return message;
    }

    private static <T> T decode(String json, Class<T> type) {
        if (isBlank(json)) {
            throw new IllegalArgumentException("Le JSON JMS est vide.");
        }
        try {
            return GSON.fromJson(json, type);
        } catch (JsonParseException ex) {
            throw new IllegalArgumentException("JSON JMS invalide : " + ex.getMessage(), ex);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
