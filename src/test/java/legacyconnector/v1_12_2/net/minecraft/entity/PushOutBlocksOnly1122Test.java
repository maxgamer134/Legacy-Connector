package legacyconnector.v1_12_2.net.minecraft.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Entity.pushOutOfBlocks of 1.12.2 leaves an entity alone when no block's box meets it. */
class PushOutBlocksOnly1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Every block is {@code block}, and another entity's solid box (a boat's) fills the place. */
    private static CollisionGetter world(BlockState block) {
        return new CollisionGetter() {
            @Override
            public BlockState getBlockState(BlockPos pos) {
                return block;
            }

            @Override
            public FluidState getFluidState(BlockPos pos) {
                return block.getFluidState();
            }

            @Override
            public BlockEntity getBlockEntity(BlockPos pos) {
                return null;
            }

            @Override
            public int getHeight() {
                return 256;
            }

            @Override
            public int getMinBuildHeight() {
                return 0;
            }

            @Override
            public WorldBorder getWorldBorder() {
                return new WorldBorder();
            }

            @Override
            public BlockGetter getChunkForCollisions(int x, int z) {
                return this;
            }

            @Override
            public List<VoxelShape> getEntityCollisions(net.minecraft.world.entity.Entity entity, AABB box) {
                return List.of(Shapes.create(box));
            }
        };
    }

    private static final AABB BOX = new AABB(0.25, 64.25, 0.25, 0.75, 64.75, 0.75);

    @Test
    void anotherEntitysBoxDoesNotCount() {
        assertTrue(Entity.mcc$meetsNoBlock(world(Blocks.AIR.defaultBlockState()), BOX));
    }

    @Test
    void aBlockDoes() {
        assertFalse(Entity.mcc$meetsNoBlock(world(Blocks.STONE.defaultBlockState()), BOX));
    }
}
