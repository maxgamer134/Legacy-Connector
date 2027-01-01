package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface;
import legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OriginalBlocks1710;
import org.kylebeep.legacyconnector.v1_7_10.bridge.WorldNotes1710;

/** What a 1.7.10 mod is told of a modern mod's dimension. */
class ModernDimensions1710Test {
    private static final int TYPE = 7191;
    private final Supplier<Set<ResourceLocation>> levels = DimensionManager.mcc$levels;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void start() {
        DimensionManager.mcc$used(null);
    }

    @AfterEach
    void end() {
        DimensionManager.mcc$levels = levels;
        DimensionManager.mcc$used(null);
    }

    private static void server(String... dimensions) {
        Set<ResourceLocation> keys = Set.of(dimensions).stream().map(ResourceLocation::parse).collect(java.util.stream.Collectors.toSet());
        DimensionManager.mcc$levels = () -> keys;
    }

    private static int number(String dimension) {
        return WorldProvider.dimensionId(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dimension)));
    }

    @Test
    void aModernDimensionIsRegisteredForModsAndNoModsOwnForTheLayer() {
        Integer[] listed = DimensionManager.getStaticDimensionIDs();
        int mars = number("mod:mars");
        assertFalse(DimensionManager.isDimensionRegistered(mars), "no server");
        server("mod:mars");
        assertTrue(DimensionManager.isDimensionRegistered(mars));
        assertFalse(DimensionManager.isDimensionRegistered(number("mod:moon")), "not in this server");
        assertTrue(DimensionManager.isDimensionRegistered(-1));
        assertFalse(DimensionManager.mcc$registered(mars));
        assertNull(new OriginalBlocks1710().dimensionKey(mars), "no key of a 1.7.10 mod's dimension, so no level is made for it");
        assertFalse(DimensionManager.mcc$modDimensions().containsKey(mars));
        assertArrayEquals(listed, DimensionManager.getStaticDimensionIDs());
    }

    @Test
    void aClientIsToldWhichDimensionsTheServerHas() {
        server("mod:mars");
        int mars = number("mod:mars");
        var sent = new WorldNotes1710().sentDimensions();
        assertEquals(java.util.Map.of("mod:mars", mars), sent);
        DimensionManager.mcc$levels = () -> null;
        assertFalse(DimensionManager.isDimensionRegistered(mars));
        new WorldNotes1710().serversDimensions(sent);
        assertTrue(DimensionManager.isDimensionRegistered(mars));
        org.kylebeep.legacyconnector.core.WorldStateReset.clientLoggedOut();
        assertFalse(DimensionManager.isDimensionRegistered(mars), "left the server");
    }

    @Test
    void aModKeepsTheNumberItUsedInThisWorld() {
        server("mod:mars");
        int mars = number("mod:mars");
        DimensionManager.mcc$used(new int[] {mars});
        assertFalse(DimensionManager.isDimensionRegistered(mars), "free for its mod, which registers it when the server has started");
        assertTrue(DimensionManager.registerProviderType(TYPE, WorldProviderSurface.class, false));
        try {
            DimensionManager.registerDimension(mars, TYPE);
            assertTrue(DimensionManager.isDimensionRegistered(mars));
            assertTrue(DimensionManager.mcc$registered(mars));
            DimensionManager.unregisterDimension(mars);
        } finally {
            DimensionManager.unregisterProviderType(TYPE);
        }
    }

    @Test
    void theNextFreeNumberIsNoModernDimensions() {
        DimensionManager.mcc$levels = () -> null;
        int free = DimensionManager.getNextFreeDimId();
        String taken = null;
        for (int i = 0; taken == null; i++) if (2 + Math.floorMod(("mod:d" + i).hashCode(), 1 << 20) == free) taken = "mod:d" + i;
        assertEquals(free, number(taken));
        server(taken);
        assertNotEquals(free, DimensionManager.getNextFreeDimId());
        server("mod:mars");
        assertEquals(free, DimensionManager.getNextFreeDimId());
    }
}
