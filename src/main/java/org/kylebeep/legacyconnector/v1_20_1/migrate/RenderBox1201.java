package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The box a block entity is drawn in (1.13.2 to 1.20.1): Forge asked the block entity, {@code IForgeBlockEntity.getRenderBoundingBox()}, and left out one
 * whose box was out of view. NeoForge asks the renderer, whose default is the one block, so a large machine, a beam or a portal vanished as soon as its own
 * block left the view. The loader gives a mod's renderer without a box of its own the block entity's.
 */
public final class RenderBox1201 {
    /** A block entity class of a translated mod with its own {@code getRenderBoundingBox}. */
    public interface Own {
        AABB getRenderBoundingBox();
    }

    private RenderBox1201() {}

    /** NeoForge's {@code renderer.getRenderBoundingBox(blockEntity)} for a mod's renderer. */
    public static AABB ofRenderer(Object renderer, BlockEntity be) {
        return of(be);
    }

    /**
     * The box NeoForge looks for in the view: a mod's block entity with a box of its own is asked whatever draws it, as Forge did. The game's renderers
     * (a mod's chest under {@code ChestRenderer}) have boxes for the game's blocks.
     */
    public static AABB seen(BlockEntity be, java.util.function.Supplier<AABB> renderers) {
        return be instanceof Own own ? own.getRenderBoundingBox() : renderers.get();
    }

    /** {@code blockEntity.getRenderBoundingBox()}. */
    public static AABB of(BlockEntity be) {
        if (be instanceof Own own) return own.getRenderBoundingBox();
        return standard(be);
    }

    /** {@code super.getRenderBoundingBox()}, Forge's default: the block's collision shape, everywhere for a block without one. */
    public static AABB standard(BlockEntity be) {
        BlockState state = be.getBlockState();
        Block block = state.getBlock();
        BlockPos pos = be.getBlockPos();
        if (block == Blocks.ENCHANTING_TABLE) return new AABB(pos);
        if (block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST) return box(pos, -1, 0, -1, 2, 2, 2);
        if (block == Blocks.STRUCTURE_BLOCK || block == Blocks.BEACON) return AABB.INFINITE;
        try {
            VoxelShape shape = state.getCollisionShape(be.getLevel(), pos);
            return shape.isEmpty() ? AABB.INFINITE : shape.bounds().move(pos);
        } catch (Exception notThereYet) {
            // Forge's own answer when the level does not hold the block yet
            return box(pos, -1, 0, -1, 1, 1, 1);
        }
    }

    private static AABB box(BlockPos p, int x0, int y0, int z0, int x1, int y1, int z1) {
        return new AABB(p.getX() + x0, p.getY() + y0, p.getZ() + z0, p.getX() + x1, p.getY() + y1, p.getZ() + z1);
    }
}
