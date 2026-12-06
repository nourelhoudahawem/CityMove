package com.citymove.simulator;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SimulationPaceTest {
    @Test
    void normalModeKeepsWallClockMovementAndTestModeScalesOnlyExplicitly() {
        assertEquals(1000L, SimulationPace.NORMAL.scaleElapsed(1000L));
        assertEquals(60_000L, SimulationPace.ACCELERATED_TEST.scaleElapsed(1000L));
        assertEquals(0L, SimulationPace.ACCELERATED_TEST.scaleElapsed(0L));
    }
}
