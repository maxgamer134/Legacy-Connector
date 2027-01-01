package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * InitNoiseField for the first chunk, when the generator has no array yet. 1.12.2's Nether made it before the event, 1.7.10's End after it, and a handler that
 * answers (DENY) has made the field itself.
 */
class FirstNoiseFieldTest {
    public static final class Fills1122 {
        final List<Integer> sizes = new ArrayList<>();

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void field(legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.ChunkGeneratorEvent.InitNoiseField event) {
            assertNotNull(event.getNoisefield(), "a handler fills what it is given");
            sizes.add(event.getNoisefield().length);
            java.util.Arrays.fill(event.getNoisefield(), 7.0D);
            event.setResult(legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DENY);
        }
    }

    public static final class Makes1710 {
        final List<double[]> given = new ArrayList<>();

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void field(legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.ChunkProviderEvent.InitNoiseField event) {
            given.add(event.noisefield);
            event.noisefield = new double[event.sizeX * event.sizeY * event.sizeZ];
            event.noisefield[0] = 7.0D;
            event.setResult(legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result.DENY);
        }
    }

    private static double[] first(Object generator, String method) throws ReflectiveOperationException {
        var m = generator.getClass().getDeclaredMethod(method, double[].class, int.class, int.class, int.class, int.class, int.class, int.class);
        m.setAccessible(true);
        return (double[]) m.invoke(generator, null, 0, 0, 0, 2, 3, 2);
    }

    @Test
    void theNetherOf1122GivesItsArray() throws ReflectiveOperationException {
        GameForTests.boot();
        var mod = new Fills1122();
        var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        bus.register(mod);
        try {
            double[] field = first(Allocated.of(legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkGeneratorHell.class), "getHeights");
            assertEquals(List.of(12), mod.sizes);
            assertEquals(7.0D, field[11]);
        } finally {
            bus.unregister(mod);
        }
    }

    @Test
    void theEndOf1710AsksFirst() throws ReflectiveOperationException {
        GameForTests.boot();
        var mod = new Makes1710();
        var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        bus.register(mod);
        try {
            double[] field = first(Allocated.of(legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderEnd.class), "initializeNoiseField");
            assertEquals(java.util.Collections.singletonList(null), mod.given);
            assertArrayEquals(new double[] {7, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0}, field);
        } finally {
            bus.unregister(mod);
        }
    }
}
