package com.xlxyvergil.xlvergilbaubles.defense;

import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public class GriseoCooldownsTest {
    @Test public void expiresWithoutAnyFurtherHit() {
        var table = new GriseoCooldowns();
        for (int i = 0; i < 10000; i++) table.start(new UUID(0, i), 10, 20);
        UUID survivor = new UUID(1, 1);
        table.start(survivor, 10, 40);
        table.prune(30);
        assertEquals(1, table.size());
        assertTrue(table.active(survivor, 30));
        table.clear();
        assertEquals(0, table.size());
    }

    @Test public void blockedHitsDoNotRenewOrDependOnSweep() {
        var table = new GriseoCooldowns();
        UUID id = new UUID(1, 2);
        table.start(id, 0, 0);
        assertEquals(0, table.size());
        table.start(id, 0, 5);
        table.start(id, 4, 10);
        assertFalse(table.active(id, 5));
        table.start(id, 5, 10);
        table.prune(10);
        assertTrue(table.active(id, 14));
        table.prune(15);
        assertEquals(0, table.size());
    }
}
