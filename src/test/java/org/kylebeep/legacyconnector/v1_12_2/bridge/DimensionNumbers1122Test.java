package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A dimension has one number, whoever is asked: mods compare a packet's, an event's and the player's with each other. */
class DimensionNumbers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aModernModsDimension() {
        ResourceKey<Level> deep = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("othermod", "deep"));
        ResourceKey<Level> high = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("othermod", "high"));
        int number = DimensionManager.mcc$idOf(deep);
        assertEquals(number, WorldBridge1122.dimensionId(deep));
        assertEquals(number, EventBridge1122.dimensionId(deep));
        assertNotEquals(number, WorldBridge1122.dimensionId(high));
        // the next world numbers its own dimensions
        org.kylebeep.legacyconnector.core.WorldStateReset.serverStopped();
        assertEquals(WorldBridge1122.dimensionId(high), DimensionManager.mcc$idOf(high));
        assertEquals(WorldBridge1122.dimensionId(deep), DimensionManager.mcc$idOf(deep));
        assertEquals(0, EventBridge1122.dimensionId(null));
        assertEquals(0, WorldBridge1122.dimensionId(Level.OVERWORLD));
        assertEquals(-1, WorldBridge1122.dimensionId(Level.NETHER));
        assertEquals(1, WorldBridge1122.dimensionId(Level.END));
    }
}
