package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkGeneratorEnd;
import legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkGeneratorHell;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.ChunkGeneratorEvent;
import legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderEnd;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.ChunkProviderEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** InitNoiseField, read from the bytecode: 1.12.2's Nether makes the field before it asks, its End and 1.7.10's End after; a refusal keeps the event's field. */
class NoiseFieldEventsTest {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    public static final class New {
        double[] seen;
        boolean asked;

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void noise(ChunkGeneratorEvent.InitNoiseField event) {
            asked = true;
            seen = event.getNoisefield();
            event.setResult(legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DENY);
        }
    }

    public static final class Old {
        final double[] own = {7};
        double[] seen = own;

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void noise(ChunkProviderEvent.InitNoiseField event) {
            seen = event.noisefield;
            event.noisefield = own;
            event.setResult(legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result.DENY);
        }
    }

    private static Object field(Class<?> type, String method) throws ReflectiveOperationException {
        var m = type.getDeclaredMethod(method, double[].class, int.class, int.class, int.class, int.class, int.class, int.class);
        m.setAccessible(true);
        return m.invoke(Allocated.of(type), null, 0, 0, 0, 3, 5, 3);
    }

    @Test
    void theNetherHandsOutAFieldToFill() throws ReflectiveOperationException {
        var mod = new New();
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(mod);
        try {
            Object made = field(ChunkGeneratorHell.class, "getHeights");
            assertNotNull(mod.seen);
            assertEquals(45, mod.seen.length);
            assertSame(mod.seen, made);
            mod.asked = false;
            assertNull(field(ChunkGeneratorEnd.class, "getHeights"));
            assertEquals(true, mod.asked);
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(mod);
        }
    }

    @Test
    void theOldEndAsksAtAll() throws ReflectiveOperationException {
        var mod = new Old();
        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(mod);
        try {
            assertSame(mod.own, field(ChunkProviderEnd.class, "initializeNoiseField"));
            assertNull(mod.seen);
        } finally {
            legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(mod);
        }
    }
}
