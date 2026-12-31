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

/** The game's one spawn point decides first; those the old mods keep by dimension, as up to 1.12.2, only without a valid one. */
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

    /** The bed slept in last is the game's one point, wherever it stands; the one at home stays the overworld's for the old mods. */
    @Test
    void theBedSleptInLastIsTheGames() throws ReflectiveOperationException {
        var player = player();
        player.setRespawnPosition(Level.OVERWORLD, HOME, 0.0F, false, false);
        sleep(player, LAND, AWAY);
        assertEquals(LAND, player.getRespawnDimension());
        assertEquals(AWAY, player.getRespawnPosition());
        assertEquals(new SpawnPoints.Point(AWAY, false), SpawnPoints.of(player, LAND));
        assertEquals(new SpawnPoints.Point(HOME, false), SpawnPoints.of(player, Level.OVERWORLD));
        assertEquals(Set.of(LAND, Level.OVERWORLD), SpawnPoints.dimensions(player));
        // a mod takes the dimension's point away: the bed at home is the game's again
        SpawnPoints.set(player, LAND, null, false);
        assertNull(SpawnPoints.of(player, LAND));
        assertEquals(Level.OVERWORLD, player.getRespawnDimension());
        assertEquals(HOME, player.getRespawnPosition());
        assertNull(SpawnPoints.get(player.getPersistentData(), Level.OVERWORLD));
        // back home after a night there
        sleep(player, LAND, AWAY);
        sleep(player, Level.OVERWORLD, HOME);
        assertEquals(HOME, player.getRespawnPosition());
        assertEquals(new SpawnPoints.Point(AWAY, false), SpawnPoints.of(player, LAND));
    }

    /** The game's own setter: the event, then its fields. */
    private static void sleep(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos) {
        var event = new PlayerSetSpawnEvent(player, dimension, pos, false);
        SpawnPoints.onSet(event);
        assertFalse(event.isCanceled());
        player.setRespawnPosition(dimension, pos, 0.0F, false, false);
    }

    /** A mod's own bed sets the point by the old call; a mod that names a place without a bed sets its dimension's rule. */
    @Test
    void aModsOwnBedIsABed() throws ReflectiveOperationException {
        var player = AServerPlayer.of(level(LAND, Map.of(AWAY, Blocks.RED_BED.defaultBlockState(), AWAY.below(), Blocks.STONE.defaultBlockState(),
                AWAY.below().east(), Blocks.STONE.defaultBlockState(), AWAY.below().west(), Blocks.STONE.defaultBlockState())).withServer(), GameType.SURVIVAL);
        player.setRespawnPosition(Level.OVERWORLD, HOME, 0.0F, false, false);
        SpawnPoints.set(player, LAND, HOME, false);
        assertEquals(Level.OVERWORLD, player.getRespawnDimension());
        SpawnPoints.set(player, LAND, AWAY, false);
        assertEquals(LAND, player.getRespawnDimension());
        assertEquals(AWAY, player.getRespawnPosition());
        assertEquals(new SpawnPoints.Point(HOME, false), SpawnPoints.of(player, Level.OVERWORLD));
        // while that one is the game's, a mod's new point there replaces it
        SpawnPoints.set(player, LAND, HOME, true);
        assertEquals(new SpawnPoints.Point(HOME, true), SpawnPoints.of(player, LAND));
        assertEquals(LAND, player.getRespawnDimension());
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

    private static BlocksLevel level(ResourceKey<Level> dimension, Map<BlockPos, BlockState> blocks) throws ReflectiveOperationException {
        var level = BlocksLevel.of(blocks).withWorldData();
        org.kylebeep.legacyconnector.Allocated.set(level, Level.class, "dimension", dimension);
        return level;
    }

    private static net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent death(ServerPlayer player, BlocksLevel home) {
        return death(player, home, false);
    }

    private static net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent death(ServerPlayer player, BlocksLevel home, boolean blocked) {
        var bed = new net.minecraft.world.level.portal.DimensionTransition(home, HOME.getBottomCenter(), net.minecraft.world.phys.Vec3.ZERO, 0.0F, 0.0F, blocked,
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
        SpawnPoints.set(player, LAND, AWAY, true);
        var event = death(player, nether);
        assertTrue(SpawnPoints.place(event, land, (at, who) -> HOME));
        assertTrue(event.copyOriginalSpawnPosition());
        SpawnPoints.place(event, land, (at, who) -> HOME);
        assertEquals(3, nether.getBlockState(HOME).getValue(charge)); // once
        SpawnPoints.send(event, event.getOriginalDimensionTransition());
        assertEquals(2, nether.getBlockState(HOME).getValue(charge)); // used after all
        // after the End nothing is taken, nor for a forced point
        SpawnPoints.place(new net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent(player, event.getOriginalDimensionTransition(), true), land,
                (at, who) -> AWAY);
        player.setRespawnPosition(Level.NETHER, HOME, 0.0F, true, false);
        SpawnPoints.place(death(player, nether), land, (at, who) -> AWAY);
        assertEquals(2, nether.getBlockState(HOME).getValue(charge));
    }

    /** The game found no valid point: the dimension's own point, then its spawn place; the word about a blocked bed is kept. */
    @Test
    void withoutAPointTheOldDimensionDecides() throws ReflectiveOperationException {
        var player = player();
        var home = level(Level.OVERWORLD, Map.of());
        var land = level(LAND, Map.of());
        for (boolean blocked : new boolean[] {false, true}) {
            var event = death(player, home, blocked);
            SpawnPoints.bringTo(event, land, (at, who) -> AWAY);
            assertEquals(land, event.getDimensionTransition().newLevel());
            assertEquals(AWAY.getBottomCenter(), event.getDimensionTransition().pos());
            assertEquals(blocked, event.getDimensionTransition().missingRespawnBlock());
            assertEquals(!blocked, event.copyOriginalSpawnPosition());
            // the overworld: as the game found it
            event = death(player, home, blocked);
            SpawnPoints.bringTo(event, home, (at, who) -> AWAY);
            assertEquals(event.getOriginalDimensionTransition(), event.getDimensionTransition());
        }
        SpawnPoints.set(player, LAND, HOME, true);
        var event = death(player, home, true);
        SpawnPoints.bringTo(event, land, (at, who) -> AWAY);
        assertEquals(HOME.getX() + 0.5D, event.getDimensionTransition().pos().x, 1.0E-9D);
        assertTrue(event.getDimensionTransition().missingRespawnBlock());
        // a bed that is gone there is told of as well
        SpawnPoints.set(player, LAND, HOME, false);
        event = death(player, home, false);
        SpawnPoints.bringTo(event, land, (at, who) -> AWAY);
        assertEquals(AWAY.getBottomCenter(), event.getDimensionTransition().pos());
        assertTrue(event.getDimensionTransition().missingRespawnBlock());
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
