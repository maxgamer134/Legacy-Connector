package org.kylebeep.legacyconnector.v1_12_2.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.level.LevelTimeAccess;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ChangedGetter;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodGetters1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** A coremod changed the moon phase: the brightness the game reads for slimes and the difficulty is that phase's too. */
class ChangedMoon1122Test {
    /** The overworld's provider as the coremod leaves it. */
    public static class HalfMoon extends WorldProviderSurface {
        @Override
        public int getMoonPhase(long worldTime) {
            return 6;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static BlocksLevel level(WorldProvider provider) throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        Allocated.set(level, net.minecraft.world.level.Level.class, "levelData", Allocated.of(PrimaryLevelData.class));
        World.mcc$set$provider(WorldBridge1122.wrap(level), provider);
        return level;
    }

    @Test
    void theBrightnessFollowsTheChangedPhase() throws Exception {
        var level = level(new HalfMoon());
        assertEquals(1.0F, DimensionTime1122.moonBrightness(level, 1.0F), "nobody changed it");
        ChangedGetter.with(CoremodGetters1122.MOON, HalfMoon.class, Set.of(HalfMoon.class, WorldProviderSurface.class), () -> {
            assertEquals(6, DimensionTime1122.moonPhase(level, 0));
            assertEquals(0.5F, DimensionTime1122.moonBrightness(level, 1.0F));
            assertEquals(1.0F, DimensionTime1122.moonBrightness(level(new WorldProviderSurface()), 1.0F), "another provider's stays");
        });
    }

    /** The mixin that asks sits on the game's own method. */
    @Test
    void theGameStillHasTheMethod() throws Exception {
        assertEquals(float.class, LevelTimeAccess.class.getMethod("getMoonBrightness").getReturnType());
    }
}
