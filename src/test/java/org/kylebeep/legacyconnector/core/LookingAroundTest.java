package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's blocks look at their support when a 1.7.10 or 1.12.2 mod notifies them, as the old ones did. */
class LookingAroundTest {
    private static final BlockPos AT = new BlockPos(8, 64, 8);
    private BlocksLevel level;

    /** Nobody listens for vibrations. */
    static final class Silent extends net.minecraft.world.level.gameevent.GameEventDispatcher {
        private Silent() {
            super(null);
        }

        @Override
        public void post(net.minecraft.core.Holder<net.minecraft.world.level.gameevent.GameEvent> event, net.minecraft.world.phys.Vec3 at,
                net.minecraft.world.level.gameevent.GameEvent.Context context) {}
    }

    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    @BeforeEach
    void empty() throws Exception {
        level = BlocksLevel.of(Map.of()).writable().withDrops(Blocks.WALL_TORCH, Items.TORCH).withWorldData();
        Allocated.set(level, net.minecraft.world.level.Level.class, "neighborUpdater", new net.minecraft.world.level.redstone.InstantNeighborUpdater(level));
        Allocated.set(level, net.minecraft.world.level.Level.class, "random", net.minecraft.util.RandomSource.create(1));
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "gameEventDispatcher", Allocated.of(Silent.class));
        var players = Allocated.of(net.minecraft.server.dedicated.DedicatedPlayerList.class);
        Allocated.set(players, net.minecraft.server.players.PlayerList.class, "players", new ArrayList<>());
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "playerList", players);
        // a broken block asks the running server for the enchantments of the tool (no layers: RegistryLayer would freeze the registries other tests have open)
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "registries", new net.minecraft.core.LayeredRegistryAccess<net.minecraft.server.RegistryLayer>(java.util.List.of()));
        running(level.getServer());
    }

    @AfterEach
    void leave() throws Exception {
        running(null);
    }

    private static void running(net.minecraft.server.MinecraftServer server) throws ReflectiveOperationException {
        var current = net.neoforged.neoforge.server.ServerLifecycleHooks.class.getDeclaredField("currentServer");
        current.setAccessible(true);
        current.set(null, server);
    }

    private legacyconnector.v1_7_10.net.minecraft.world.World old1710() {
        return new legacyconnector.v1_7_10.net.minecraft.world.World(level) {};
    }

    private legacyconnector.v1_12_2.net.minecraft.world.World old1122() {
        return new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
    }

    private static BlockState torch(Direction facing) {
        return Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, facing);
    }

    @Test
    void anUnsupportedTorchDropsFromAnySide1710() {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            level.put(AT, torch(facing));
            int dropped = level.added.size();
            old1710().notifyBlocksOfNeighborChange(8, 63, 8, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone);
            assertTrue(level.getBlockState(AT).isAir(), facing.toString());
            assertEquals(dropped + 1, level.added.size());
        }
    }

    @Test
    void aSupportedTorchStays() {
        level.put(AT, torch(Direction.EAST));
        level.put(AT.west(), Blocks.STONE.defaultBlockState());
        old1710().notifyBlocksOfNeighborChange(8, 63, 8, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone);
        old1710().notifyBlockOfNeighborChange(8, 64, 8, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone);
        assertEquals(torch(Direction.EAST), level.getBlockState(AT));
    }

    @Test
    void theSkippedSideAndTheSingleBlock1710() {
        level.put(AT, torch(Direction.EAST));
        old1710().notifyBlocksOfNeighborChange(8, 63, 8, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 1);
        assertEquals(torch(Direction.EAST), level.getBlockState(AT), "the side above was left out");
        old1710().notifyBlockOfNeighborChange(8, 64, 8, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone);
        assertTrue(level.getBlockState(AT).isAir());
    }

    @Test
    void theSame1122() {
        var stone = legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE;
        var below = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 63, 8);
        level.put(AT, torch(Direction.EAST));
        old1122().notifyNeighborsOfStateChange(below, stone, false);
        assertTrue(level.getBlockState(AT).isAir());
        level.put(AT, torch(Direction.EAST));
        old1122().notifyNeighborsOfStateExcept(below, stone, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP);
        assertEquals(torch(Direction.EAST), level.getBlockState(AT));
        old1122().neighborChanged(below.up(), stone, below);
        assertTrue(level.getBlockState(AT).isAir());
    }

    @Test
    void anObserverSeesNoChange() {
        var observer = Blocks.OBSERVER.defaultBlockState().setValue(net.minecraft.world.level.block.ObserverBlock.FACING, Direction.DOWN);
        level.put(AT, observer);
        old1710().notifyBlocksOfNeighborChange(8, 63, 8, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone); // a tick here would fail: the level has no list of them
        assertEquals(observer, level.getBlockState(AT));
    }
}
