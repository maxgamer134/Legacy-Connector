package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

/** {@code ICuriosItemHandler.getLootingLevel(source, target, base)} is what the worn items add, as in 1.20.1, and not the number it was given. */
class CuriosLooting1201Test {
    @Test
    void theWornItemsAreAsked() {
        ICuriosItemHandler worn = (ICuriosItemHandler) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {ICuriosItemHandler.class},
                (proxy, method, args) -> method.getName().equals("getLootingLevel") ? 5 : null);
        assertEquals(5, CuriosCompat.lootingLevel(worn, null, null, 2));
    }

    /** Without a kill there is no context: a mod's own method is asked with nothing. */
    @Test
    void noContextIsNoSourceAndNoTarget() {
        assertNull(CuriosCompat.damageSource(null));
        assertNull(CuriosCompat.looter(null));
        assertEquals(0, CuriosCompat.baseLooting(null));
    }
}
