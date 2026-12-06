package com.citymove.clients.control;

import com.citymove.common.messaging.AlertMessage;
import com.citymove.common.messaging.JmsMessageCodec;
import com.citymove.ui.component.StatusBadge;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ControlDashboardFrameTest {
    @Test
    void shouldRenderServiceRestorationWithoutChangingExistingAlertBadges() {
        StatusBadge restored = ControlDashboardFrame.alertBadge("REPRISE_SERVICE");
        assertEquals("Service restored", restored.getText());
        assertEquals(StatusBadge.Tone.ACTIVE, restored.getTone());

        assertBadge("PANNE", "Breakdown", StatusBadge.Tone.BROKEN);
        assertBadge("AUTRE", "Breakdown", StatusBadge.Tone.BROKEN);
        assertBadge("RETARD", "Delay", StatusBadge.Tone.DELAYED);
        assertBadge("HORS_LIGNE", "Offline", StatusBadge.Tone.OFFLINE);
        assertBadge("SIGNAL_PERDU", "Offline", StatusBadge.Tone.OFFLINE);
    }

    @Test
    void shouldDecodeJmsAlertsAndMapThemToControlCenterBadges() {
        assertDecodedBadge("PANNE", "Breakdown", StatusBadge.Tone.BROKEN);
        assertDecodedBadge("RETARD", "Delay", StatusBadge.Tone.DELAYED);
        assertDecodedBadge("SIGNAL_PERDU", "Offline", StatusBadge.Tone.OFFLINE);
        assertDecodedBadge("REPRISE_SERVICE", "Service restored", StatusBadge.Tone.ACTIVE);
    }

    private static void assertDecodedBadge(String type, String expectedText, StatusBadge.Tone expectedTone) {
        String json = JmsMessageCodec.encodeAlert(new AlertMessage("A-" + type, "BUS-1", type,
                "REPRISE_SERVICE".equals(type) ? "INFO" : "WARNING", "Event " + type, 1000L, false));
        AlertMessage decoded = JmsMessageCodec.decodeAlert(json);
        assertBadge(decoded.getAlertType(), expectedText, expectedTone);
    }

    private static void assertBadge(String type, String text, StatusBadge.Tone tone) {
        StatusBadge badge = ControlDashboardFrame.alertBadge(type);
        assertEquals(text, badge.getText());
        assertEquals(tone, badge.getTone());
    }
}
