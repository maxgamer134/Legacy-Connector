package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Up to 1.12.2 each dimension had its own spawn point, and the one of the dimension respawned in decided. */
class SpawnPointsTest {
    private static final ResourceKey<Level> LAND = land("land"), OTHER = land("other");
    private static final BlockPos HOME = new BlockPos(1, 64, 1), AWAY = new BlockPos(9, 70, 9);

    @BeforeAll
    static void boot() {
        GameForTests.living();
        SpawnPoints.old(location -> "spawnpointstest".equals(location.getNamespace()));
    }

    private static ResourceKey<Level> land(String name) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("spawnpointstest", name));
    }

    private static ServerPlayer player() throws ReflectiveOperationException {
        return AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
    }

    @Test
    void aPointInAModsDimensionLeavesTheBedAtHome() throws ReflectiveOperationException {
        var player = player();
        SpawnPoints.set(player, Level.OVERWORLD, HOME, false);
        SpawnPoints.set(player, LAND, AWAY, true);
        assertEquals(HOME, player.getRespawnPosition());
        assertEquals(Level.OVERWORLD, player.getRespawnDimension());
        assertEquals(new SpawnPoints.Point(HOME, false), SpawnPoints.of(player, Level.OVERWORLD));
        assertEquals(new SpawnPoints.Point(AWAY, true), SpawnPoints.of(player, LAND));
        assertEquals(new SpawnPoints.Point(AWAY, true), SpawnPoints.of(player, 7, key -> key.equals(LAND) ? 7 : 0));
        assertNull(SpawnPoints.of(player, OTHER));
        SpawnPoints.set(player, LAND, null, false);
        assertNull(SpawnPoints.of(player, LAND));
        SpawnPoints.set(player, Level.OVERWORLD, null, false);
        assertNull(player.getRespawnPosition());
    }

    @Test
    void aWorldSavedBeforeKeepsItsPoint() throws ReflectiveOperationException {
        var player = player();
        player.setRespawnPosition(LAND, AWAY, 0.0F, true, false);
        assertEquals(LAND, player.getRespawnDimension());
        SpawnPoints.keepSaved(player);
        assertNull(player.getRespawnPosition());
        assertEquals(new SpawnPoints.Point(AWAY, true), SpawnPoints.of(player, LAND));
        // the bed at home is not touched
        player.setRespawnPosition(Level.OVERWORLD, HOME, 0.0F, false, false);
        SpawnPoints.keepSaved(player);
        assertEquals(HOME, player.getRespawnPosition());
    }

    /** The game copies only this part of a player's own data to the player made after a death. */
    @Test
    void thePointsLieWhereDeathLeavesThem() {
        var data = new CompoundTag();
        SpawnPoints.put(data, LAND, AWAY, false);
        SpawnPoints.put(data, OTHER, HOME, true);
        assertEquals(Set.of("PlayerPersisted"), data.getAllKeys());
        SpawnPoints.put(data, LAND, null, false);
        assertNull(SpawnPoints.get(data, LAND));
        assertEquals(new SpawnPoints.Point(HOME, true), SpawnPoints.get(data, OTHER));
    }

    @Test
    void aBedSleptInThereIsThatDimensionsToo() throws ReflectiveOperationException {
        var player = player();
        var there = new PlayerSetSpawnEvent(player, LAND, AWAY, false);
        SpawnPoints.onSet(there);
        assertTrue(there.isCanceled());
        assertEquals(new SpawnPoints.Point(AWAY, false), SpawnPoints.of(player, LAND));
        var told = ((AServerPlayer) player).told;
        assertEquals(java.util.List.of(net.minecraft.network.chat.Component.translatable("block.minecraft.set_spawn")), told);
        SpawnPoints.onSet(new PlayerSetSpawnEvent(player, LAND, AWAY, false)); // the same bed again
        SpawnPoints.onSet(new PlayerSetSpawnEvent(player, LAND, HOME, true)); // a command's
        assertEquals(1, told.size());
        // a respawn anchor in the Nether stays the game's own
        var nether = new PlayerSetSpawnEvent(player, Level.NETHER, AWAY, false);
        SpawnPoints.onSet(nether);
        assertFalse(nether.isCanceled());
    }

    private static BlocksLevel level(ResourceKey<Level> dimension, Map<BlockPos, BlockState> blocks) throws ReflectiveOperationException {
        var level = BlocksLevel.of(blocks).withWorldData();
        org.kylebeep.legacyconnector.Allocated.set(level, Level.class, "dimension", dimension);
        return level;
    }

    private static net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent death(ServerPlayer player, BlocksLevel home) {
        var bed = new net.minecraft.world.level.portal.DimensionTransition(home, HOME.getBottomCenter(), net.minecraft.world.phys.Vec3.ZERO, 0.0F, 0.0F,
                net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING);
        return new net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent(player, bed, false);
    }

    /** The game takes the charge before anyone can send the player elsewhere. */
    @Test
    void anAnchorThatIsNotUsedKeepsItsCharge() throws ReflectiveOperationException {
        var charge = net.minecraft.world.level.block.RespawnAnchorBlock.CHARGE;
        var player = player();
        player.setRespawnPosition(Level.NETHER, HOME, 0.0F, false, false);
        var nether = level(Level.NETHER, Map.of(HOME, Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(charge, 2))).writable();
        var land = level(LAND, Map.of());
        var event = death(player, nether);
        SpawnPoints.bringTo(event, nether, (at, who) -> AWAY);
        assertEquals(2, nether.getBlockState(HOME).getValue(charge)); // used
        SpawnPoints.bringTo(event, land, (at, who) -> AWAY);
        SpawnPoints.bringTo(event, land, (at, who) -> HOME);
        assertEquals(3, nether.getBlockState(HOME).getValue(charge)); // once
        SpawnPoints.send(event, event.getOriginalDimensionTransition());
        assertEquals(2, nether.getBlockState(HOME).getValue(charge)); // used after all
        // after the End nothing is taken, nor for a forced point
        SpawnPoints.bringTo(new net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent(player, event.getOriginalDimensionTransition(), true), land,
                (at, who) -> AWAY);
        player.setRespawnPosition(Level.NETHER, HOME, 0.0F, true, false);
        SpawnPoints.bringTo(death(player, nether), land, (at, who) -> AWAY);
        assertEquals(2, nether.getBlockState(HOME).getValue(charge));
    }

    @Test
    void aPlayerWhoComesInHasTheOldSavesPointMoved() throws ReflectiveOperationException {
        var player = player();
        player.setRespawnPosition(LAND, AWAY, 0.0F, true, false);
        var bus = net.neoforged.bus.api.BusBuilder.builder().build();
        SpawnPoints.listen(bus);
        bus.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(player));
        assertNull(player.getRespawnPosition());
        assertEquals(new SpawnPoints.Point(AWAY, true), SpawnPoints.of(player, LAND));
        assertTrue(bus.post(new PlayerSetSpawnEvent(player, LAND, HOME, false)).isCanceled());
    }

    /** The original asks no bed of another dimension, and takes none away. */
    @Test
    void whoDiesThereComesBackThere() throws ReflectiveOperationException {
        var player = player();
        player.setRespawnPosition(Level.OVERWORLD, HOME, 0.0F, false, false);
        var home = level(Level.OVERWORLD, Map.of());
        var land = level(LAND, Map.of());
        var event = death(player, home);
        SpawnPoints.bringTo(event, land, (at, who) -> AWAY);
        assertEquals(land, event.getDimensionTransition().newLevel());
        assertEquals(AWAY.getBottomCenter(), event.getDimensionTransition().pos());
        assertFalse(event.getDimensionTransition().missingRespawnBlock());
        assertTrue(event.copyOriginalSpawnPosition());
        // its own point goes before the spawn place
        SpawnPoints.set(player, LAND, HOME, true);
        event = death(player, home);
        SpawnPoints.bringTo(event, land, (at, who) -> AWAY);
        assertEquals(HOME.getX() + 0.5D, event.getDimensionTransition().pos().x, 1.0E-9D);
        // the provider names the overworld: the bed at home, as the game found it
        event = death(player, home);
        SpawnPoints.bringTo(event, home, (at, who) -> AWAY);
        assertEquals(HOME.getBottomCenter(), event.getDimensionTransition().pos());
    }

    @Test
    void thePlaceIsNeitherRockNorWaterNorTheVoid() throws ReflectiveOperationException {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        for (int y = 60; y <= 66; y++) blocks.put(new BlockPos(1, y, 1), Blocks.STONE.defaultBlockState());
        assertEquals(new BlockPos(1, 67, 1), SpawnPoints.ground(level(LAND, blocks), HOME));
        for (int y = 67; y <= 69; y++) blocks.put(new BlockPos(1, y, 1), Blocks.WATER.defaultBlockState());
        assertEquals(new BlockPos(1, 70, 1), SpawnPoints.ground(level(LAND, blocks), HOME));
        assertEquals(new BlockPos(9, 81, 1), SpawnPoints.ground(level(LAND, Map.of(new BlockPos(9, 80, 1), Blocks.STONE.defaultBlockState())), HOME));
        assertNull(SpawnPoints.ground(level(LAND, Map.of()), HOME));
    }

    @Test
    void aForcedPointNeedsRoomAndAnyOtherABed() throws ReflectiveOperationException {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        blocks.put(HOME, Blocks.STONE.defaultBlockState());
        var level = BlocksLevel.of(blocks);
        assertEquals(70.1D, SpawnPoints.spot(level, new SpawnPoints.Point(AWAY, true)).y, 1.0E-9D);
        assertNull(SpawnPoints.spot(level, new SpawnPoints.Point(AWAY, false)));
        assertNull(SpawnPoints.spot(level, new SpawnPoints.Point(HOME, true)));
    }
}
