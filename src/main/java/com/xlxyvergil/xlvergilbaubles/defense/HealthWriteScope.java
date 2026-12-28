package com.xlxyvergil.xlvergilbaubles.defense;

import java.util.Objects;

/** A one-write marker for the exact health write made by a normal damage call. */
public final class HealthWriteScope {
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();

    private HealthWriteScope() {
    }

    /** Runs the write with a thread-local marker, restoring any outer marker even on failure. */
    public static void run(Object entity, float expectedValue, Runnable write) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(write, "write");
        Frame previous = CURRENT.get();
        CURRENT.set(new Frame(entity, expectedValue));
        try {
            write.run();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    /** Consumes only the innermost marker when identity and exact float bits match. */
    public static boolean consume(Object entity, float value) {
        Frame frame = CURRENT.get();
        if (frame == null || frame.consumed || frame.entity != entity
                || Float.floatToRawIntBits(frame.expectedValue) != Float.floatToRawIntBits(value)) {
            return false;
        }
        frame.consumed = true;
        return true;
    }

    private static final class Frame {
        private final Object entity;
        private final float expectedValue;
        private boolean consumed;

        private Frame(Object entity, float expectedValue) {
            this.entity = entity;
            this.expectedValue = expectedValue;
        }
    }
}
