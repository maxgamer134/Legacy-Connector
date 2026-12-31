package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.SpawnPoints;
import testmod1122.RespawnRules1122;

/** The dimension's provider says where a player who died in it comes back, and the point he has there decides the place. */
class OwnPoint1122Test {
    private static final ResourceKey<Level> SEVEN = org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.levelKey(7), EIGHT = org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.levelKey(8);
    private static final ResourceKey<Level> MODERN = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("ownpointtest", "modern"));
    private static final BlockPos HOME = new BlockPos(1, 64, 1), AWAY = new BlockPos(9, 70, 9);
    private final Map<ResourceKey<Level>, ServerLevel> levels = new LinkedHashMap<>();

    @BeforeAll
    static void boot() {
        GameForTests.living();
        SpawnPoints.register(BusBuilder.builder().build(), location -> org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.idOf(location) != null);
    }

    @BeforeEach
    void server() throws ReflectiveOperationException {
        var home = BlocksLevel.of(Map.of()).withWorldData().withServer();
        MinecraftServer server = home.getServer();
        levels.put(Level.OVERWORLD, home);
        for (var key : java.util.List.of(Level.NETHER, SEVEN, EIGHT, MODERN)) {
            var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
            Allocated.set(level, Level.class, "dimension", key);
            Allocated.set(level, ServerLevel.class, "server", server);
            Allocated.set(level, BlocksLevel.class, "server", server);
            levels.put(key, level);
        }
        Allocated.set(server, MinecraftServer.class, "levels", levels);
    }

    private ServerPlayer player(ResourceKey<Level> in) throws ReflectiveOperationException {
        var player = AServerPlayer.of(levels.get(in), GameType.SURVIVAL);
        Allocated.set(player, ServerPlayer.class, "server", levels.get(Level.OVERWORLD).getServer());
        Allocated.set(player, ServerPlayer.class, "respawnDimension", Level.OVERWORLD); // as its constructor does
        return player;
    }

    private static EntityPlayerMP old(ServerPlayer player) throws ReflectiveOperationException {
        var old = Allocated.of(EntityPlayerMP.class);
        Allocated.set(old, Entity.class, "mcc$entity", player);
        var remember = EntityBridge1122.class.getDeclaredMethod("remember", net.minecraft.world.entity.Entity.class, Entity.class);
        remember.setAccessible(true);
        remember.invoke(null, player, old);
        return old;
    }

    private void rules(ResourceKey<Level> dimension, boolean here, int instead) throws ReflectiveOperationException {
        var level = levels.get(dimension);
        Allocated.set(WorldBridge1122.wrap(level), World.class, "mcc$provider", new RespawnRules1122(here, instead));
    }

    private PlayerRespawnPositionEvent death(ServerPlayer player) {
        return new PlayerRespawnPositionEvent(player, new DimensionTransition(levels.get(Level.OVERWORLD), HOME.getBottomCenter(), Vec3.ZERO, 0.0F, 0.0F,
                DimensionTransition.DO_NOTHING), false);
    }

    @Test
    void whoDiesWherePlayersRespawnStaysThere() throws ReflectiveOperationException {
        var player = player(SEVEN);
        old(player);
        rules(SEVEN, true, 0);
        SpawnPoints.set(player, SEVEN, AWAY, true);
        var event = death(player);
        assertTrue(DimensionHooks1122.ownPoint(event, player));
        assertSame(levels.get(SEVEN), event.getDimensionTransition().newLevel());
        assertEquals(AWAY.getX() + 0.5D, event.getDimensionTransition().pos().x, 1.0E-9D);
    }

    @Test
    void whoDiesWhereNobodyRespawnsGoesWhereTheProviderSays() throws ReflectiveOperationException {
        var player = player(SEVEN);
        old(player);
        rules(SEVEN, false, 8);
        SpawnPoints.set(player, SEVEN, HOME, true);
        SpawnPoints.set(player, EIGHT, AWAY, true);
        var event = death(player);
        assertTrue(DimensionHooks1122.ownPoint(event, player));
        assertSame(levels.get(EIGHT), event.getDimensionTransition().newLevel());
        assertEquals(AWAY.getX() + 0.5D, event.getDimensionTransition().pos().x, 1.0E-9D);
        // the overworld: as the game found it
        rules(SEVEN, false, 0);
        event = death(player);
        assertTrue(DimensionHooks1122.ownPoint(event, player));
        assertSame(event.getOriginalDimensionTransition(), event.getDimensionTransition());
    }

    private PlayerRespawnPositionEvent death(ServerPlayer player, ResourceKey<Level> to, boolean blocked, boolean afterTheEnd) {
        return new PlayerRespawnPositionEvent(player, new DimensionTransition(levels.get(to), HOME.getBottomCenter(), Vec3.ZERO, 0.0F, 0.0F, blocked,
                DimensionTransition.DO_NOTHING), afterTheEnd);
    }

    /** The modern way first: a valid point counts wherever it is, also where the provider says otherwise and where the dimension has a point of its own. */
    @Test
    void aValidBedGoesFirst() throws ReflectiveOperationException {
        for (boolean here : new boolean[] {true, false}) {
            for (var bed : java.util.List.of(Level.OVERWORLD, Level.NETHER, EIGHT)) {
                var player = player(SEVEN);
                old(player);
                rules(SEVEN, here, 8);
                SpawnPoints.set(player, SEVEN, AWAY, true);
                player.setRespawnPosition(bed, HOME, 0.0F, false, false);
                var event = death(player, bed, false, false);
                DimensionHooks1122.onRespawnPosition(event);
                assertSame(event.getOriginalDimensionTransition(), event.getDimensionTransition(), bed + " " + here);
                assertTrue(event.copyOriginalSpawnPosition());
            }
        }
    }

    /** Then the old rule: no bed, or one that is missing or blocked, of which the game still tells. */
    @Test
    void withoutAValidBedTheProviderDecides() throws ReflectiveOperationException {
        for (boolean blocked : new boolean[] {false, true}) {
            for (boolean here : new boolean[] {true, false}) {
                var player = player(SEVEN);
                old(player);
                rules(SEVEN, here, 8);
                SpawnPoints.set(player, here ? SEVEN : EIGHT, AWAY, true);
                if (blocked) player.setRespawnPosition(Level.OVERWORLD, HOME, 0.0F, false, false);
                var event = death(player, Level.OVERWORLD, blocked, false);
                DimensionHooks1122.onRespawnPosition(event);
                assertSame(levels.get(here ? SEVEN : EIGHT), event.getDimensionTransition().newLevel());
                assertEquals(AWAY.getX() + 0.5D, event.getDimensionTransition().pos().x, 1.0E-9D);
                assertEquals(blocked, event.getDimensionTransition().missingRespawnBlock());
                assertEquals(!blocked, event.copyOriginalSpawnPosition());
            }
        }
    }

    /** The way back through the End's portal is no death, and a modern mod's dimension has no old rule. */
    @Test
    void theEndsPortalAndModernDimensionsAreTheGames() throws ReflectiveOperationException {
        for (boolean blocked : new boolean[] {false, true}) {
            var player = player(SEVEN);
            old(player);
            rules(SEVEN, true, 0);
            SpawnPoints.set(player, SEVEN, AWAY, true);
            var event = death(player, Level.OVERWORLD, blocked, true);
            DimensionHooks1122.onRespawnPosition(event);
            assertSame(event.getOriginalDimensionTransition(), event.getDimensionTransition());
            player = player(MODERN);
            old(player);
            event = death(player, Level.OVERWORLD, blocked, false);
            DimensionHooks1122.onRespawnPosition(event);
            assertSame(event.getOriginalDimensionTransition(), event.getDimensionTransition());
        }
    }

    @Test
    void otherDimensionsKeepTheGamesRules() throws ReflectiveOperationException {
        for (var key : java.util.List.of(Level.OVERWORLD, Level.NETHER, MODERN)) {
            var player = player(key);
            old(player);
            var event = death(player);
            assertFalse(DimensionHooks1122.ownPoint(event, player), key.toString());
            assertSame(event.getOriginalDimensionTransition(), event.getDimensionTransition());
        }
    }

    @Test
    void theOldPlayersPointsAreKeptByDimension() throws ReflectiveOperationException {
        var player = player(SEVEN);
        var old = old(player);
        old.setSpawnChunk(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(HOME), false, 0);
        old.setSpawnChunk(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(AWAY), true, 7);
        assertEquals(HOME, player.getRespawnPosition());
        assertEquals(HOME.getX(), old.getBedLocation(0).getX());
        assertEquals(AWAY.getX(), old.getBedLocation(7).getX());
        assertFalse(old.isSpawnForced(0));
        assertTrue(old.isSpawnForced(7));
        assertNull(old.getBedLocation(8));
        old.setSpawnChunk(null, false, 7);
        assertNull(old.getBedLocation(7));
        assertEquals(HOME, player.getRespawnPosition());
    }

    /** 1.12.2's setSpawnPoint asked the handlers once, wherever the player was. */
    @Test
    void theHandlersAreAskedOnce() throws ReflectiveOperationException {
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        var shutdown = bus.getClass().getDeclaredField("shutdown");
        shutdown.setAccessible(true);
        boolean wasShutDown = shutdown.getBoolean(bus);
        var asked = new java.util.ArrayList<ResourceKey<Level>>();
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent> handler = e -> asked.add(e.getSpawnLevel());
        bus.start();
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent.class, handler);
        try {
            for (var key : java.util.List.of(Level.OVERWORLD, Level.NETHER, SEVEN, MODERN)) {
                asked.clear();
                var player = player(key);
                old(player).setSpawnPoint(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(AWAY), true);
                assertEquals(java.util.List.of(key), asked);
                assertEquals(new SpawnPoints.Point(AWAY, true), SpawnPoints.of(player, key));
            }
        } finally {
            bus.unregister(handler);
            shutdown.setBoolean(bus, wasShutDown);
        }
    }
}
