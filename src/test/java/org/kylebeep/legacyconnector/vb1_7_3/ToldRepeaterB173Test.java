package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.vb1_7_3.net.minecraft.block.Block;
import legacyconnector.vb1_7_3.net.minecraft.block.material.Material;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.LevelTicks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A Beta mod that calls a vanilla block's own neighbour hook: the native block looks around. */
class ToldRepeaterB173Test {
    private static final BlockPos AT = new BlockPos(5, 70, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aRepeaterStarts() throws ReflectiveOperationException {
        var repeater = Blocks.REPEATER.defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, repeater, AT.below(), Blocks.STONE.defaultBlockState(),
                AT.relative(repeater.getValue(RepeaterBlock.FACING)), Blocks.REDSTONE_BLOCK.defaultBlockState())).withWorldData().withServer().writable();
        var ticks = new LevelTicks<net.minecraft.world.level.block.Block>(chunk -> true, () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
        ticks.addContainer(ChunkPos.containing(AT), new LevelChunkTicks<>());
        Allocated.set(level, ServerLevel.class, "blockTicks", ticks);
        var world = Allocated.of(World.class);
        Allocated.set(world, World.class, "mcc$level", level);

        var view = Allocated.of(Block.class);
        view.mcc$initVanilla(world.getBlockId(5, 70, 5), 0, Material.STONE, 1, Block.DEFAULT_SOUND_GROUP, "diode");
        view.mcc$modern = Blocks.REPEATER;
        view.neighborUpdate(world, 6, 70, 5, 1);
        assertEquals(0, ticks.count(), "another block is there");
        view.neighborUpdate(world, 5, 70, 5, 0);
        assertEquals(1, ticks.count());
    }
}
