package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.core.BoxShapes;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;

/**
 * The outline and collision boxes of a mod's block that runs in a vanilla one and draws itself (a door its tile entity's renderer moves): as 1.7.10 asked
 * them, at the place. Null leaves the vanilla block's: without a world to ask in, or when the mod's code fails.
 */
final class SwappedShapes1710 {
    private SwappedShapes1710() {}

    /** The block whose code is being asked on this thread: its {@code super} call reads the vanilla block's shape, not this again. */
    private static final ThreadLocal<Block> ASKED = new ThreadLocal<>();

    static VoxelShape outline(Block block, BlockGetter level, BlockPos pos) {
        World world = world(level);
        if (world == null || ASKED.get() == block) return null;
        Block outer = ASKED.get();
        synchronized (block) { // its bounds are fields of the one block object
            ASKED.set(block);
            try {
                int x = pos.getX(), y = pos.getY(), z = pos.getZ();
                block.setBlockBoundsBasedOnState(world, x, y, z);
                AxisAlignedBB box = block.getSelectedBoundingBoxFromPool(world, x, y, z);
                if (box == null) return null;
                double x1 = Math.max(0, box.minX - x), y1 = Math.max(0, box.minY - y), z1 = Math.max(0, box.minZ - z);
                double x2 = Math.min(1, box.maxX - x), y2 = Math.min(1, box.maxY - y), z2 = Math.min(1, box.maxZ - z);
                // no box to aim at would make the block unreachable: the vanilla block's stays
                return x2 > x1 && y2 > y1 && z2 > z1 ? net.minecraft.world.phys.shapes.Shapes.box(x1, y1, z1, x2, y2, z2) : null;
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("getSelectedBoundingBoxFromPool", block, e, null);
                return null;
            } finally {
                leave(outer);
            }
        }
    }

    /** The one box of {@code getCollisionBoundingBoxFromPool}, for a block whose class a coremod gave that method only. */
    static VoxelShape collisionBox(Block block, BlockGetter level, BlockPos pos) {
        World world = world(level);
        if (world == null || ASKED.get() == block) return null;
        Block outer = ASKED.get();
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        synchronized (block) {
            ASKED.set(block);
            try {
                block.setBlockBoundsBasedOnState(world, x, y, z);
                AxisAlignedBB box = block.getCollisionBoundingBoxFromPool(world, x, y, z);
                var shape = new BoxShapes();
                if (box != null) shape.add(box.minX - x, box.minY - y, box.minZ - z, box.maxX - x, box.maxY - y, box.maxZ - z);
                return shape.shape();
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("getCollisionBoundingBoxFromPool", block, e, null);
                return null;
            } finally {
                leave(outer);
            }
        }
    }

    static VoxelShape collision(Block block, BlockGetter level, BlockPos pos, CollisionContext context) {
        World world = world(level);
        if (world == null || ASKED.get() == block) return null;
        Block outer = ASKED.get();
        List<Object> boxes = new ArrayList<>();
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        synchronized (block) {
            ASKED.set(block);
            try {
                var entity = context instanceof EntityCollisionContext e && e.getEntity() != null ? EntityBridge.wrap(e.getEntity()) : null;
                block.setBlockBoundsBasedOnState(world, x, y, z);
                block.addCollisionBoxesToList(world, x, y, z, AxisAlignedBB.getBoundingBox(x - 1, y - 1, z - 1, x + 2, y + 2, z + 2), boxes, entity);
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("addCollisionBoxesToList", block, e, null);
                return null;
            } finally {
                leave(outer);
            }
        }
        var shape = new BoxShapes();
        for (Object o : boxes) if (o instanceof AxisAlignedBB b) shape.add(b.minX - x, b.minY - y, b.minZ - z, b.maxX - x, b.maxY - y, b.maxZ - z);
        return shape.shape();
    }

    private static void leave(Block outer) {
        if (outer == null) ASKED.remove();
        else ASKED.set(outer);
    }

    private static World world(BlockGetter level) {
        LevelAccessor viewed = org.kylebeep.legacyconnector.core.LevelViews.of(level);
        return viewed == null ? null : World.mcc$wrap(viewed);
    }
}
