package org.kylebeep.legacyconnector.v1_12_2.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import org.junit.jupiter.api.Test;
import testmod1122.OwnHooks;

/** Only a mod's provider that declares a hook is asked it. */
class ProviderHooks1122Test {
    @Test
    void theProvidersOwnHooksAreFound() {
        assertTrue(DimensionTime1122.declares(OwnHooks.DryProvider.class, "setAllowedSpawnTypes", boolean.class, boolean.class));
        assertTrue(DimensionTime1122.declares(OwnHooks.DryProvider.class, "canDoLightning", Chunk.class));
        assertTrue(DimensionTime1122.declares(OwnHooks.DryProvider.class, "canDoRainSnowIce", Chunk.class));
        assertFalse(DimensionTime1122.declares(OwnHooks.DryProvider.class, "updateWeather"));
        assertFalse(DimensionTime1122.declares(WorldProviderSurface.class, "canDoRainSnowIce", Chunk.class));
    }

    @Test
    void aProviderThatKeepsItsSpawnPointIsAsked() {
        var pos = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
        assertTrue(org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(OwnHooks.DryProvider.class, "setSpawnPoint", pos));
        assertFalse(org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(WorldProviderSurface.class, "setSpawnPoint", pos));
    }

    @Test
    void theOldStructureNamesAreFound() {
        java.util.function.Function<String, String> name =
                id -> org.kylebeep.legacyconnector.v1_12_2.bridge.Structures1122.nameOf(net.minecraft.resources.Identifier.parse(id));
        assertEquals("Stronghold", name.apply("minecraft:stronghold"));
        assertEquals("Village", name.apply("minecraft:village_plains"));
        assertNull(name.apply("minecraft:trial_chambers"));
        assertNull(name.apply("other:stronghold"));
    }

    /** The mixin that asks the world type how far players spread is optional: a renamed method would switch it off without an error. */
    @Test
    void theSpawnRadiusIsStillAsked() throws ReflectiveOperationException {
        net.minecraft.server.level.ServerPlayer.class.getDeclaredMethod("adjustSpawnLocation", net.minecraft.server.level.ServerLevel.class, net.minecraft.core.BlockPos.class);
        net.minecraft.server.MinecraftServer.class.getMethod("getSpawnRadius", net.minecraft.server.level.ServerLevel.class);
    }

    /** Snow above 100 only, and no ice at all. */
    public static class ColdPeaks extends WorldProviderSurface {
        @Override
        public boolean canBlockFreeze(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, boolean flag) {
            return false;
        }

        @Override
        public boolean canSnowAt(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, boolean flag) {
            return pos.getY() > 100;
        }
    }

    @Test
    void theProviderDecidesWhereSnowAndIceForm() {
        var low = new net.minecraft.core.BlockPos(0, 64, 0);
        var peaks = new ColdPeaks();
        assertEquals(false, DimensionTime1122.formsAt(peaks, low, true));
        assertEquals(false, DimensionTime1122.formsAt(peaks, low, false));
        assertEquals(true, DimensionTime1122.formsAt(peaks, low.atY(120), false));
        org.junit.jupiter.api.Assertions.assertNull(DimensionTime1122.formsAt(new legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface(), low, true));
        org.junit.jupiter.api.Assertions.assertNull(DimensionTime1122.formsAt(null, low, false));
    }
}
