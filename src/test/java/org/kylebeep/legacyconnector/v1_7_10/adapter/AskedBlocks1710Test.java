package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView;

/** The questions 1.7.10 asked a mod's block, read from the bytecode of World.isAirBlock, WorldServer.scheduleBlockUpdateWithPriority and BlockLog.breakBlock. */
class AskedBlocks1710Test {
    static class Odd extends Block {
        final List<String> asked = new ArrayList<>();
        boolean air, leaves, now = true;

        Odd() {
            super(Material.rock);
        }

        @Override
        public boolean isAir(IBlockAccess world, int x, int y, int z) {
            return air;
        }

        @Override
        public boolean isLeaves(IBlockAccess world, int x, int y, int z) {
            return leaves;
        }

        @Override
        public void beginLeavesDecay(World world, int x, int y, int z) {
            asked.add("decay " + x + " " + y + " " + z);
        }

        @Override
        public boolean requiresUpdates() {
            return now;
        }

        @Override
        public void updateTick(World world, int x, int y, int z, Random rand) {
            asked.add("tick " + y);
            if (y < 72) world.scheduleBlockUpdate(x, y + 1, z, this, 5);
        }
    }

    private static Odd odd;
    private BlocksLevel level;
    private World world;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        odd = new Odd();
        odd.mcc$modern = LegacyBlockAdapter.create(odd).block();
        tags(List.of(net.minecraft.tags.BlockTags.LOGS));
    }

    @AfterAll
    static void untag() throws ReflectiveOperationException {
        tags(List.of());
    }

    private static void tags(List<?> tags) throws ReflectiveOperationException {
        var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bind.setAccessible(true);
        bind.invoke(net.minecraft.world.level.block.Blocks.OAK_LOG.builtInRegistryHolder(), tags);
    }

    @BeforeEach
    void enter() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        level.writes = true;
        world = World.mcc$wrap(level);
        odd.asked.clear();
        odd.air = odd.leaves = false;
        odd.now = true;
    }

    private static net.minecraft.world.level.block.state.BlockState modern() {
        return ((net.minecraft.world.level.block.Block) odd.mcc$modern).defaultBlockState();
    }

    @Test
    void aBlockSaysItselfWhetherItIsAir() {
        level.put(new BlockPos(3, 70, 5), modern());
        assertFalse(world.isAirBlock(3, 70, 5));
        assertFalse(BlockAccessView.of(level).isAirBlock(3, 70, 5));
        odd.air = true;
        assertTrue(world.isAirBlock(3, 70, 5));
        assertTrue(BlockAccessView.of(level).isAirBlock(3, 70, 5));
    }

    @Test
    void leavesHearOfTheGamesLogs() {
        level.put(new BlockPos(7, 66, 9), modern());
        level.put(new BlockPos(8, 70, 5), modern());
        for (boolean leaves : new boolean[] {false, true}) {
            odd.leaves = leaves;
            level.put(new BlockPos(3, 70, 5), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState());
            world.setBlockToAir(3, 70, 5);
            assertEquals(leaves ? List.of("decay 7 66 9") : List.of(), odd.asked);
        }
    }

    @Test
    void updatesAtOnceWhileAGeneratorSaysSo() {
        for (int y = 70; y < 74; y++) level.put(new BlockPos(3, y, 5), modern());
        legacyconnector.v1_7_10.net.minecraft.world.World.mcc$set$scheduledUpdatesAreImmediate(world, true);
        try {
            world.scheduleBlockUpdate(3, 70, 5, odd, 5);
        } finally {
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$set$scheduledUpdatesAreImmediate(world, false);
        }
        assertEquals(List.of("tick 70", "tick 71", "tick 72"), odd.asked);
    }
}
