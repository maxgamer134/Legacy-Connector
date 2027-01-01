package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Landed1710;

/** {@code World.getLightBrightness} reads the table of the dimension's provider. */
class ProviderLight1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theProvidersTableAnswers() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        level.light = 7;
        var world = World.mcc$wrap(level);
        var provider = new Landed1710.Inverted();
        provider.registerWorld(world);
        Allocated.set(world, World.class, "mcc$provider", provider);
        assertEquals(0.65F, world.getLightBrightness(3, 70, 5), 1.0E-6F);
        level.light = 0;
        assertEquals(1.0F, world.getLightBrightness(3, 70, 5), 1.0E-6F);
        Allocated.set(world, World.class, "mcc$provider", new WorldProviderSurface());
        assertEquals(0.0F, world.getLightBrightness(3, 70, 5), 1.0E-6F, "the game's own curve");
    }
}
