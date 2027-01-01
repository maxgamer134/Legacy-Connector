package org.kylebeep.legacyconnector.v1_6_4;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_6_4.bridge.Mc125Host;
import org.kylebeep.legacyconnector.v1_6_4.bridge.ModLoaderHooks125;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** With Minecraft 1.2.5 hosting off (the default), the run-time paths shared with the other versions behave as before. */
class Mc125InertTest {
    @BeforeAll
    static void off() {
        System.clearProperty(Mc125Host.PROPERTY);
    }

    @Test
    void offByDefault() {
        assertFalse(Mc125Host.active());
    }

    /** FML's own ModLoader ticks (1.3 to 1.6.4) took the clock and the answer as ModLoader 1.2.5 did. */
    @Test
    void tickHooksGoByTheClockAndTheirAnswer() {
        ModLoaderHooks125.Hooks<String> hooks = new ModLoaderHooks125.Hooks<>();
        hooks.add("clock", true);
        hooks.add("always", false);
        hooks.add("once", false);
        List<String> calls = new ArrayList<>();
        for (int i = 0; i < 2; i++) hooks.run(i == 1, m -> {
            calls.add(m);
            return !m.equals("once");
        });
        assertEquals(List.of("always", "once", "clock", "always"), calls);
        assertEquals(2, hooks.size());
    }

    @Test
    void modLoaderMpRegistrationsAreNoOpsLikeBefore() {
        legacyconnector.v1_6_4.net.minecraft.src.ModLoaderMp.registerEntityTrackerEntry(Mc125InertTest.class, true, 77);
        assertNull(legacyconnector.v1_6_4.net.minecraft.src.ModLoaderMp.handleEntityTrackerEntries(new Mc125InertTest()));
        legacyconnector.v1_6_4.net.minecraft.src.ModLoaderMp.registerNetClientHandlerEntity(Mc125InertTest.class, true, 77);
        assertNull(legacyconnector.v1_6_4.net.minecraft.src.ModLoaderMp.handleNetClientHandlerEntities(77));
    }
}
