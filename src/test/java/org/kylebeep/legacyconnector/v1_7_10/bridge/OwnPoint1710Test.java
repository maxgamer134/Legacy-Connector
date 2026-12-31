package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.world.World;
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
import testmod1710.RespawnRules1710;

/** The dimension's provider says where a player who died in it comes back, and the point he has there decides the place. */
class OwnPoint1710Test {
    private static final ResourceKey<Level> SEVEN = org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.levelKey(7), EIGHT = org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.levelKey(8);
    private static final ResourceKey<Level> MODERN = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("ownpointtest", "modern"));
    private static final BlockPos HOME = new BlockPos(1, 64, 1), AWAY = new BlockPos(9, 70, 9);
    private final Map<ResourceKey<Level>, ServerLevel> levels = new LinkedHashMap<>();

    @BeforeAll
    static void boot() {
        GameForTests.living();
        SpawnPoints.register(BusBuilder.builder().build(), location -> org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.idOf(location) != null);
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
        return player;
    }

    private static EntityPlayerMP old(ServerPlayer player) throws ReflectiveOperationException {
        var old = Allocated.of(EntityPlayerMP.class);
        Allocated.set(old, Entity.class, "mcc$entity", player);
        ((AServerPlayer) player).legacyconnector$setSlot1710(old);
        return old;
    }

    private void rules(ResourceKey<Level> dimension, boolean here, int instead) throws ReflectiveOperationException {
        var level = levels.get(dimension);
        Allocated.set(World.mcc$wrap(level), World.class, "mcc$provider", new RespawnRules1710(here, instead));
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
        assertTrue(DimensionHooks1710.ownPoint(event, player));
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
        assertTrue(DimensionHooks1710.ownPoint(event, player));
        assertSame(levels.get(EIGHT), event.getDimensionTransition().newLevel());
        assertEquals(AWAY.getX() + 0.5D, event.getDimensionTransition().pos().x, 1.0E-9D);
        // the overworld: as the game found it
        rules(SEVEN, false, 0);
        event = death(player);
        assertTrue(DimensionHooks1710.ownPoint(event, player));
        assertSame(event.getOriginalDimensionTransition(), event.getDimensionTransition());
    }

    @Test
    void otherDimensionsKeepTheGamesRules() throws ReflectiveOperationException {
        for (var key : java.util.List.of(Level.OVERWORLD, Level.NETHER, MODERN)) {
            var player = player(key);
            old(player);
            var event = death(player);
            assertFalse(DimensionHooks1710.ownPoint(event, player), key.toString());
            assertSame(event.getOriginalDimensionTransition(), event.getDimensionTransition());
        }
    }

    @Test
    void theOldPlayersPointsAreKeptByDimension() throws ReflectiveOperationException {
        var player = player(SEVEN);
        var old = old(player);
        old.setSpawnChunk(new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(1, 64, 1), false, 0);
        old.setSpawnChunk(new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(9, 70, 9), true, 7);
        assertEquals(HOME, player.getRespawnPosition());
        assertEquals(1, old.getBedLocation(0).posX);
        assertEquals(9, old.getBedLocation(7).posX);
        assertFalse(old.isSpawnForced(0));
        assertTrue(old.isSpawnForced(7));
        assertNull(old.getBedLocation(8));
        old.setSpawnChunk(null, false, 7);
        assertNull(old.getBedLocation(7));
        assertEquals(HOME, player.getRespawnPosition());
    }
}
