package com.citymove.common.protocol;

import com.citymove.common.model.BusState;
import com.citymove.common.model.BusTelemetry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TcpJsonCodecTest {

    @Test
    void shouldEncodeAndDecodeValidTelemetryRequest() {
        BusTelemetry telemetry = new BusTelemetry(
                "BUS-101", "L1", 250.5, 410.0, 36.2,
                BusState.EN_SERVICE, "ST-2", 1700000000000L
        );
        TcpTelemetryRequest request = TcpTelemetryRequest.telemetry(telemetry);

        String json = TcpJsonCodec.encodeRequest(request);
        assertFalse(json.contains("\n"));

        TcpTelemetryRequest decoded = TcpJsonCodec.decodeAndValidateRequest(json);
        assertEquals(TcpMessageType.TELEMETRY, decoded.getType());
        assertEquals("BUS-101", decoded.getTelemetry().getBusId());
        assertEquals("L1", decoded.getTelemetry().getLineId());
        assertEquals(36.2, decoded.getTelemetry().getSpeedKmh(), 0.001);
        assertEquals(BusState.EN_SERVICE, decoded.getTelemetry().getStatus());
    }

    @Test
    void shouldCarryOptionalTripIdAndAcceptLegacyTelemetryWithoutIt() {
        BusTelemetry planned = new BusTelemetry("BUS-101", "TRIP-1", "L1", 10.0, 20.0, 25.0,
                BusState.EN_SERVICE, "ST-2", 1700000000000L);
        String json = TcpJsonCodec.encodeRequest(TcpTelemetryRequest.telemetry(planned));
        assertTrue(json.contains("\"tripId\":\"TRIP-1\""));
        assertEquals("TRIP-1", TcpJsonCodec.decodeAndValidateRequest(json).getTelemetry().getTripId());

        String legacy = "{\"protocolVersion\":\"1.0\",\"type\":\"TELEMETRY\",\"telemetry\":"
                + "{\"busId\":\"BUS-101\",\"lineId\":\"L1\",\"x\":1,\"y\":2,"
                + "\"speedKmh\":20,\"status\":\"EN_SERVICE\",\"targetStationId\":\"ST-2\",\"timestamp\":1700000000000}}";
        assertEquals(null, TcpJsonCodec.decodeAndValidateRequest(legacy).getTelemetry().getTripId());
    }

    @Test
    void shouldRoundTripMotionModeAndRejectInconsistentModeTripPairs() {
        BusTelemetry scheduled = new BusTelemetry("BUS-101", "TRIP-1", "L1", 10.0, 20.0, 25.0,
                BusState.EN_SERVICE, "ST-2", 1700000000000L);
        scheduled.setMotionMode("SCHEDULED_TRIP");
        String scheduledJson = TcpJsonCodec.encodeRequest(TcpTelemetryRequest.telemetry(scheduled));
        assertTrue(scheduledJson.contains("\"motionMode\":\"SCHEDULED_TRIP\""));
        BusTelemetry decoded = TcpJsonCodec.decodeAndValidateRequest(scheduledJson).getTelemetry();
        assertEquals("SCHEDULED_TRIP", decoded.getMotionMode());
        assertEquals("TRIP-1", decoded.getTripId());

        BusTelemetry reposition = new BusTelemetry("BUS-101", "L1", 10.0, 20.0, 25.0,
                BusState.EN_SERVICE, "ST-2", 1700000000000L);
        reposition.setMotionMode("REPOSITIONING");
        assertEquals("REPOSITIONING", TcpJsonCodec.decodeAndValidateRequest(
                TcpJsonCodec.encodeRequest(TcpTelemetryRequest.telemetry(reposition)))
                .getTelemetry().getMotionMode());

        BusTelemetry scheduledWithoutTrip = new BusTelemetry("BUS-101", "L1", 10.0, 20.0, 25.0,
                BusState.EN_SERVICE, "ST-2", 1700000000000L);
        scheduledWithoutTrip.setMotionMode("SCHEDULED_TRIP");
        assertThrows(IllegalArgumentException.class,
                () -> TcpJsonCodec.encodeRequest(TcpTelemetryRequest.telemetry(scheduledWithoutTrip)));

        reposition.setTripId("TRIP-1");
        assertThrows(IllegalArgumentException.class,
                () -> TcpJsonCodec.encodeRequest(TcpTelemetryRequest.telemetry(reposition)));
        reposition.setTripId(null);
        reposition.setMotionMode("UNKNOWN");
        assertThrows(IllegalArgumentException.class,
                () -> TcpJsonCodec.encodeRequest(TcpTelemetryRequest.telemetry(reposition)));
    }

    @Test
    void shouldEncodeAndDecodeAckAndErrorResponses() {
        TcpResponse ack = TcpResponse.ack("BUS-101", "OK");
        TcpResponse decodedAck = TcpJsonCodec.decodeResponse(TcpJsonCodec.encodeResponse(ack));
        assertTrue(decodedAck.isSuccess());
        assertEquals(TcpMessageType.ACK, decodedAck.getType());
        assertEquals("BUS-101", decodedAck.getBusId());

        TcpResponse err = TcpResponse.error("BUS-999", "Bus inconnu");
        TcpResponse decodedErr = TcpJsonCodec.decodeResponse(TcpJsonCodec.encodeResponse(err));
        assertFalse(decodedErr.isSuccess());
        assertEquals(TcpMessageType.ERROR, decodedErr.getType());
        assertNotNull(decodedErr.getMessage());
    }

    @Test
    void shouldRejectMalformedOrInvalidTelemetryPayloads() {
        assertThrows(IllegalArgumentException.class, () -> TcpJsonCodec.decodeAndValidateRequest(""));
        assertThrows(IllegalArgumentException.class, () -> TcpJsonCodec.decodeAndValidateRequest("{bad-json"));

        BusTelemetry missingBus = new BusTelemetry(
                " ", "L1", 10.0, 20.0, 25.0,
                BusState.EN_SERVICE, "ST-1", 1700000000000L
        );
        assertThrows(IllegalArgumentException.class,
                () -> TcpJsonCodec.encodeRequest(TcpTelemetryRequest.telemetry(missingBus)));

        BusTelemetry negativeSpeed = new BusTelemetry(
                "BUS-101", "L1", 10.0, 20.0, -5.0,
                BusState.EN_SERVICE, "ST-1", 1700000000000L
        );
        assertThrows(IllegalArgumentException.class,
                () -> TcpJsonCodec.encodeRequest(TcpTelemetryRequest.telemetry(negativeSpeed)));

        String ackSentAsRequest = TcpJsonCodec.encodeResponse(TcpResponse.ack("BUS-101", "not a request"));
        assertThrows(IllegalArgumentException.class,
                () -> TcpJsonCodec.decodeAndValidateRequest(ackSentAsRequest));
    }

    @Test
    void shouldRejectUnsupportedProtocolVersionsAndOversizedResponses() {
        String unsupportedVersion = "{\"protocolVersion\":\"9.9\",\"type\":\"TELEMETRY\","
                + "\"telemetry\":{\"busId\":\"BUS-101\",\"lineId\":\"L1\",\"x\":1,\"y\":2,"
                + "\"speedKmh\":20,\"status\":\"EN_SERVICE\",\"timestamp\":1700000000000}}";
        assertThrows(IllegalArgumentException.class,
                () -> TcpJsonCodec.decodeAndValidateRequest(unsupportedVersion));

        String oversizedResponse = new String(new char[ TcpProtocol.MAX_MESSAGE_LENGTH + 1 ]).replace('\0', 'x');
        assertThrows(IllegalArgumentException.class, () -> TcpJsonCodec.decodeResponse(oversizedResponse));
    }
}
