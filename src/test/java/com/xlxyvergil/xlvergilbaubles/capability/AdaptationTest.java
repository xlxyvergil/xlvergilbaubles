package com.xlxyvergil.xlvergilbaubles.capability;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class AdaptationTest {
    @Test public void directAndTypedDamageKeepSeparateCountsAndExpire() {
        var memory = new XlAdaptationCapability.AdaptInstance(0.2, 20, 2);
        assertEquals(1, memory.record("type:minecraft:generic", 0));
        assertEquals(1, memory.record("direct:", 1));
        assertEquals(1, memory.record("type:other:generic", 2));
        assertEquals(2, memory.record("type:minecraft:generic", 3));
        assertEquals(2, memory.record("type:minecraft:generic", 4));
        assertEquals(1, memory.stacks("direct:"));
        assertEquals(1, memory.record("type:minecraft:generic", 25));
        assertEquals(0, memory.stacks("direct:"));
    }

    @Test public void evictsLeastRecentTypeWithoutDroppingHotTypes() {
        var memory = new XlAdaptationCapability.AdaptInstance(0.2, 20, 5);
        int limit = XlAdaptationCapability.AdaptInstance.MAX_TYPES;
        for (int i = 0; i < limit; i++) memory.record("type:" + i, 0);
        memory.record("type:0", 1);
        memory.record("direct:", 2);
        assertEquals(2, memory.stacks("type:0"));
        assertEquals(0, memory.stacks("type:1"));
        assertEquals(1, memory.stacks("direct:"));
    }
}
