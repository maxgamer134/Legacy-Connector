package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockFalling;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.ChunkInTheMaking;

/** A block that began to fall in a random tick: a write at its old place after that tick no longer takes the falling block away. */
class RandomTickOver1122Test {
    private static java.lang.reflect.Field leaving;
    private static Object fell;

    /** Begins to fall when it is ticked. */
    static class Drops extends Block {
        Drops() {
            super(Material.SAND);
            setTickRandomly(true);
        }

        @Override
        public void updateTick(World world, BlockPos pos, IBlockState state, java.util.Random rand) {
            try {
                var made = leaving.getType().getDeclaredConstructors()[0];
                made.setAccessible(true);
                leaving.set(null, fell = made.newInstance(null, net.minecraft.core.BlockPos.ZERO, null));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
    }

    @BeforeAll
    static void boot() throws Exception {
        RegistryOverride1122Test.bootstrap();
        leaving = BlockFalling.class.getDeclaredField("mcc$leaving");
        leaving.setAccessible(true);
    }

    @AfterAll
    static void freezeAgain() throws Exception {
        leaving.set(null, null);
        RegistryOverride1122Test.freezeAgain();
    }

    @Test
    void theRandomTickIsOver() throws Exception {
        var block = new Drops();
        block.setRegistryName(new ResourceLocation("lcrandomtick", "drops"));
        Registries1122.BLOCKS.register(block);
        var state = BlockBridge1122.modern(block).defaultBlockState();
        var level = ChunkInTheMaking.of(net.minecraft.world.level.biome.Biomes.PLAINS).level;
        for (String tick : new String[] {"tick", "randomTick"}) {
            fell = null;
            var method = BlockBehaviour.class.getDeclaredMethod(tick, BlockState.class, ServerLevel.class, net.minecraft.core.BlockPos.class, RandomSource.class);
            method.setAccessible(true);
            method.invoke(state.getBlock(), state, level, net.minecraft.core.BlockPos.ZERO, RandomSource.create(1L));
            assertNotNull(fell, tick + " reached the block");
            assertNull(leaving.get(null), tick);
        }
    }
}
