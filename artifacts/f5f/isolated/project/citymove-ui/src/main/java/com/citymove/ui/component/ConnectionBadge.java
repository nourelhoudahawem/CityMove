package com.citymove.ui.component;

/** Connection-specific wording and tone on the shared status badge. */
public final class ConnectionBadge extends StatusBadge {
    public enum State { CONNECTED, RECONNECTING, DISCONNECTED }
    public ConnectionBadge(State state, String text) { super(text, tone(state)); }
    private static Tone tone(State state) {
        if (state == null) throw new IllegalArgumentException("Connection state is required.");
        switch (state) { case CONNECTED:return Tone.ACTIVE; case RECONNECTING:return Tone.DELAYED; default:return Tone.BROKEN; }
    }
}
