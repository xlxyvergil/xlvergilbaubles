package com.xlxyvergil.xlvergilbaubles.defense;

/** Regression coverage for nested health writes and thread-local cleanup. */
public final class HealthWriteScopeTest {
    @org.junit.Test
    public void isolatesNestedWritesAndCleansUpOnFailure() {
        Object entity = new Object();
        Object other = new Object();
        check(!HealthWriteScope.consume(entity, 5.0f));
        HealthWriteScope.run(entity, 5.0f, () -> {
            check(!HealthWriteScope.consume(other, 5.0f));
            check(!HealthWriteScope.consume(entity, 4.0f));
            HealthWriteScope.run(other, 3.0f, () -> {
                check(!HealthWriteScope.consume(entity, 5.0f));
                check(HealthWriteScope.consume(other, 3.0f));
                check(!HealthWriteScope.consume(other, 3.0f));
            });
            check(HealthWriteScope.consume(entity, 5.0f));
            check(!HealthWriteScope.consume(entity, 5.0f));
        });
        check(!HealthWriteScope.consume(entity, 5.0f));
        HealthWriteScope.run(entity, 1.0f, () -> {
            try {
                HealthWriteScope.run(entity, 2.0f, () -> { throw new IllegalStateException(); });
                throw new AssertionError("exception lost");
            } catch (IllegalStateException expected) {
                check(HealthWriteScope.consume(entity, 1.0f));
            }
        });
        try {
            HealthWriteScope.run(entity, 9.0f, () -> { throw new IllegalStateException(); });
            throw new AssertionError("exception lost");
        } catch (IllegalStateException expected) {
            check(!HealthWriteScope.consume(entity, 9.0f));
        }
        HealthWriteScope.run(entity, -0.0f, () -> {
            check(!HealthWriteScope.consume(entity, 0.0f));
            check(HealthWriteScope.consume(entity, -0.0f));
        });
        final boolean[] isolated = {false};
        HealthWriteScope.run(entity, 7.0f, () -> {
            Thread thread = new Thread(() -> isolated[0] = !HealthWriteScope.consume(entity, 7.0f));
            thread.start();
            try {
                thread.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
            check(isolated[0]);
            check(HealthWriteScope.consume(entity, 7.0f));
        });
    }

    private static void check(boolean value) {
        if (!value) {
            throw new AssertionError("HealthWriteScope check failed");
        }
    }
}
