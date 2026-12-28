package com.xlxyvergil.xlvergilbaubles.defense;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class DamageMitigationTest {
    @Test public void nonPositiveAndNonFiniteAmountsDoNotAccessEntityOrStartCooldown() {
        assertEquals(0.0F, DamageMitigation.factors(null, null, 0.0F), 0.0F);
        assertEquals(0.0F, DamageMitigation.cooldown(null, 0.0F), 0.0F);
        assertEquals(-1.0F, DamageMitigation.direct(null, -1.0F), 0.0F);
        assertTrue(Float.isNaN(DamageMitigation.direct(null, Float.NaN)));
        assertEquals(Float.POSITIVE_INFINITY, DamageMitigation.direct(null, Float.POSITIVE_INFINITY), 0.0F);
    }

    @Test public void reducesOnlyTheRequestedLoss() {
        assertEquals(17.5F, DamageMitigation.resultingHealth(20F, 10F, 2.5F), 0F);
        assertEquals(20F, DamageMitigation.resultingHealth(20F, 0F, 0F), 0F);
        assertEquals(0F, DamageMitigation.resultingHealth(20F, -50F, 35F), 0F);
    }

    @Test public void untouchedWritesPreserveExactInput() {
        assertEquals(0.000001F, DamageMitigation.resultingHealth(5000F, 0.000001F, 5000F), 0F);
        assertEquals(12F, DamageMitigation.resultingHealth(20F, 12F, Float.NaN), 0F);
        assertEquals(-5F, DamageMitigation.resultingHealth(20F, -5F, 25F), 0F);
    }
}
