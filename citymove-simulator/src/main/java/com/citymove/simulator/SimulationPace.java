package com.citymove.simulator;

/** Explicit movement pace; accelerated time is reserved for isolated F5F test data. */
enum SimulationPace {
    NORMAL(1L),
    ACCELERATED_TEST(60L);

    private final long factor;

    SimulationPace(long factor) { this.factor = factor; }

    long scaleElapsed(long elapsedMillis) {
        if (elapsedMillis <= 0L || factor == 1L) return elapsedMillis;
        if (elapsedMillis > Long.MAX_VALUE / factor) return Long.MAX_VALUE;
        return elapsedMillis * factor;
    }

    long factor() { return factor; }
}
