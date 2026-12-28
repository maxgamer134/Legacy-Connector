package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.LevelTicks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.12.2 mod that calls {@code state.neighborChanged(...)} on the game's blocks itself: they look around as if the world had told them. */
class ToldLamps1122Test {
    private static final BlockPos AT = new BlockPos(5, 70, 5);

    private final LevelTicks<Block> ticks = new LevelTicks<>(chunk -> true, () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
    private BlocksLevel level;
    private World world;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void place() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of(AT, Blocks.REDSTONE_LAMP.defaultBlockState(), AT.below(), Blocks.STONE.defaultBlockState())).withWorldData().withServer().writable();
        ticks.addContainer(ChunkPos.containing(AT), new LevelChunkTicks<>());
        Allocated.set(level, ServerLevel.class, "blockTicks", ticks);
        world = WorldBridge1122.wrap((Level) level);
    }

    private void tell() {
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(AT.getX(), AT.getY(), AT.getZ());
        world.getBlockState(pos).neighborChanged(world, pos, legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, pos.east());
    }

    private boolean lit() {
        return level.getBlockState(AT).getValue(RedstoneLampBlock.LIT);
    }

    @Test
    void aLampGoesOnAndOff() {
        level.put(AT.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        tell();
        assertTrue(lit());
        level.put(AT.east(), Blocks.AIR.defaultBlockState());
        tell();
        assertTrue(lit(), "it goes out four ticks later");
        ticks.tick(4, 100, (pos, block) -> level.getBlockState(pos).tick(level, pos, level.random));
        assertFalse(lit());
    }

    @Test
    void aRepeaterStarts() {
        var repeater = Blocks.REPEATER.defaultBlockState();
        level.put(AT, repeater);
        level.put(AT.relative(repeater.getValue(RepeaterBlock.FACING)), Blocks.REDSTONE_BLOCK.defaultBlockState());
        tell();
        assertEquals(1, ticks.count());
    }
}
