package com.twister.fx.javafx.splash;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * How far the start has come: the steps done against the steps of the last successful start. Thread-safe, as Spring
 * may create beans on several threads.
 */
public final class StartupProgress {

    /** As {@code ProgressIndicator.INDETERMINATE_PROGRESS}: nothing to measure against on the first start. */
    public static final double INDETERMINATE = -1;

    // A start may take more steps than the last one: the bar waits here until the context is ready.
    static final double MOST_BEFORE_READY = 0.99;

    private final AtomicInteger steps = new AtomicInteger();
    private volatile int expected;
    private volatile boolean ready;

    /** @param expectedSteps the steps of the last successful start; ignored unless positive */
    public void expect(int expectedSteps) {
        if (expectedSteps > 0) {
            expected = expectedSteps;
        }
    }

    public void step() {
        steps.incrementAndGet();
    }

    public int steps() {
        return steps.get();
    }

    public void ready() {
        ready = true;
    }

    /** From 0 to 1, or {@link #INDETERMINATE}. */
    public double fraction() {
        if (ready) {
            return 1;
        }
        int total = expected;
        if (total == 0) {
            return INDETERMINATE;
        }
        return Math.min(MOST_BEFORE_READY, (double) steps.get() / total);
    }
}
