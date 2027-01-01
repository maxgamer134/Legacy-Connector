package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/** The number a 1.12.2 mod is told of a modern dimension leads to that dimension, whichever way it asks. */
class ModernLevels1122Test {
    private static final ResourceLocation MARS = ResourceLocation.parse("mod:mars"), MOON = ResourceLocation.parse("mod:moon");
    private final Supplier<Set<ResourceLocation>> levels = DimensionManager.mcc$levels;
    private MinecraftServer server;
    private ServerLevel overworld, mars, moon;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void start() throws ReflectiveOperationException {
        WorldStateReset.serverStopped();
        DimensionManager.mcc$levels = () -> Set.of(MARS, MOON);
        server = Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class);
        Map<ResourceKey<Level>, ServerLevel> all = new LinkedHashMap<>();
        overworld = level(all, Level.OVERWORLD);
        moon = level(all, key(MOON));
        mars = level(all, key(MARS));
        Allocated.set(server, MinecraftServer.class, "levels", all);
    }

    @AfterEach
    void end() {
        DimensionManager.mcc$levels = levels;
        WorldStateReset.serverStopped();
    }

    private static ResourceKey<Level> key(ResourceLocation name) {
        return ResourceKey.create(Registries.DIMENSION, name);
    }

    private static ServerLevel level(Map<ResourceKey<Level>, ServerLevel> all, ResourceKey<Level> key) throws ReflectiveOperationException {
        var level = Allocated.of(ServerLevel.class);
        Allocated.set(level, Level.class, "dimension", key);
        all.put(key, level);
        return level;
    }

    @Test
    void aRegisteredNumberLeadsToItsLevel() {
        for (ServerLevel level : new ServerLevel[] {mars, moon}) {
            int number = DimensionManager.mcc$idOf(level.dimension());
            assertTrue(DimensionManager.isDimensionRegistered(number));
            assertSame(level, WorldBridge1122.levelOf(server, number));
            assertSame(level, EntityBridge1122.level(server, number));
        }
        assertSame(overworld, WorldBridge1122.levelOf(server, 0));
        assertNull(WorldBridge1122.levelOf(server, 4));
    }

    @Test
    void eventsAndEntitiesNameTheSameNumber() {
        int number = DimensionManager.mcc$idOf(mars.dimension());
        assertEquals(number, WorldBridge1122.dimensionId(mars));
        assertEquals(number, EventBridge1122.dimensionId(mars.dimension()));
        assertEquals(number, EntityBridge1122.dimensionId(mars));
    }

    /** Twilight Forest's config asks at startup: outside a world it must not get a number some world gives another dimension. */
    @Test
    void theNumberAskedForAtStartupIsTheNamesOwn() {
        int asked = org.kylebeep.legacyconnector.compat.twilightforest.TwilightForestNative1122.dimensionId();
        assertEquals(WorldBridge1122.formerId(key(ResourceLocation.parse("twilightforest:twilight_forest"))), asked);
    }

    /** What the versions before gave: 1000 and a hash of the name. */
    @Test
    void aNumberAModSavedBeforeStillLeadsThere() {
        int saved = 1000 + Math.floorMod("mod:mars".hashCode(), 1_000_000);
        assertSame(mars, WorldBridge1122.levelOf(server, saved));
        assertSame(mars, EntityBridge1122.level(server, saved));
    }
}
