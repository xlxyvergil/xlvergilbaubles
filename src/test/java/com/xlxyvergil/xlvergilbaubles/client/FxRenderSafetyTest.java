package com.xlxyvergil.xlvergilbaubles.client;

import org.junit.Test;

import static org.junit.Assert.*;

/** Exercises the production guard's control flow without a GL context. */
public class FxRenderSafetyTest {
    private static final class Fake implements FxRenderSafety.Access {
        FxRenderSafety.Snapshot current = new FxRenderSafety.Snapshot();
        int captures, restores;
        RuntimeException captureError, restoreError;
        @Override public FxRenderSafety.Snapshot capture() {
            captures++;
            if (captureError != null) throw captureError;
            return current;
        }
        @Override public void restore(FxRenderSafety.Snapshot state) {
            restores++;
            current = state;
            if (restoreError != null) throw restoreError;
        }
    }

    @Test public void normalAndNestedCallsRestoreTheirOwnEntryState() {
        Fake gl = new Fake();
        FxRenderSafety.Snapshot initial = gl.current;
        FxRenderSafety.Snapshot outer = new FxRenderSafety.Snapshot();
        FxRenderSafety.run(gl, () -> {
            gl.current = outer;
            FxRenderSafety.run(gl, () -> gl.current = new FxRenderSafety.Snapshot());
            assertSame(outer, gl.current);
        });
        assertSame(initial, gl.current);
        assertEquals(2, gl.captures);
        assertEquals(2, gl.restores);
    }

    @Test public void drawingFailureRestoresAndPropagates() {
        Fake gl = new Fake();
        FxRenderSafety.Snapshot initial = gl.current;
        RuntimeException failure = new RuntimeException("draw");
        try {
            FxRenderSafety.run(gl, () -> {
                gl.current = new FxRenderSafety.Snapshot();
                throw failure;
            });
            fail("expected draw failure");
        } catch (RuntimeException actual) {
            assertSame(failure, actual);
        }
        assertSame(initial, gl.current);
        assertEquals(1, gl.restores);
    }

    @Test public void restoreFailureIsSuppressedByDrawFailure() {
        Fake gl = new Fake();
        RuntimeException drawFailure = new RuntimeException("draw");
        gl.restoreError = new RuntimeException("restore");
        try {
            FxRenderSafety.run(gl, () -> { throw drawFailure; });
            fail("expected draw failure");
        } catch (RuntimeException actual) {
            assertSame(drawFailure, actual);
            assertArrayEquals(new Throwable[]{gl.restoreError}, actual.getSuppressed());
        }
    }

    @Test public void captureFailureDoesNotDrawOrRestore() {
        Fake gl = new Fake();
        gl.captureError = new RuntimeException("capture");
        boolean[] ran = {false};
        try {
            FxRenderSafety.run(gl, () -> ran[0] = true);
            fail("expected capture failure");
        } catch (RuntimeException actual) {
            assertSame(gl.captureError, actual);
        }
        assertFalse(ran[0]);
        assertEquals(0, gl.restores);
    }
}
