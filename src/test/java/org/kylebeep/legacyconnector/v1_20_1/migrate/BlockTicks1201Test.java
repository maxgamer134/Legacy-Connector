package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A block that grows in its {@code tick} and asks for random ticks (1.14.4 to 1.20.1) is ticked by them. */
class BlockTicks1201Test {
    private static int ticks;

    public static class Foam extends Block {
        Foam() {
            super(Properties.of().randomTicks());
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            ticks++;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aRandomTickIsATick() throws ReflectiveOperationException {
        var registry = (net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.BLOCK;
        registry.unfreeze();
        var foam = new Foam();
        BlockTicks1201.randomTick(foam, foam.defaultBlockState(), null, BlockPos.ZERO, null);
        assertEquals(1, ticks);
        // a stair made of it asks it with the stair's own state
        BlockTicks1201.randomTick(foam, Blocks.STONE_STAIRS.defaultBlockState(), null, BlockPos.ZERO, null);
        assertEquals(2, ticks);
    }
}
