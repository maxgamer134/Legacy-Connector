package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.DrawnWhole;

/**
 * Block.collisionRayTrace: setBlockBoundsBasedOnState, then the bounds. RenderGlobal.drawSelectionBox: the selection box, which no trace asks for. One block of
 * each kind mods have.
 */
class SelectionIsOnlyDrawn1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    /** Bounds in the lower half, set for the position; the selection box is given relative to the block, null: none. */
    private static class Drawn extends Block {
        final double[] box;

        Drawn(double... box) {
            super(Material.rock);
            this.box = box;
        }

        @Override
        public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
            setBlockBounds(0, 0, 0, 1, 0.5F, 1);
        }

        @Override
        public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
            return box == null ? null : AxisAlignedBB.getBoundingBox(x + box[0], y + box[1], z + box[2], x + box[3], y + box[4], z + box[5]);
        }
    }

    /** Sets its bounds nowhere but in the selection method. */
    private static class Setting extends Block {
        Setting() {
            super(Material.rock);
        }

        @Override
        public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
            setBlockBounds(0, 0, 0, 1, 0.5F, 1);
            return super.getSelectedBoundingBoxFromPool(world, x, y, z);
        }
    }

    /** All zeros, in the world's own corner. */
    private static class Zeros extends Drawn {
        @Override
        public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
            return AxisAlignedBB.getBoundingBox(0, 0, 0, 0, 0, 0);
        }
    }

    private static Block smaller, larger, beside, none, zeros, setting, same;

    @BeforeAll
    static void boot() {
        GameForTests.living();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        smaller = hosted(new Drawn(0.3, 0, 0.3, 0.7, 0.3, 0.7));
        larger = hosted(new Drawn(0, 0, 0, 2, 1, 1));
        beside = hosted(new Drawn(1, 0, 0, 2, 1, 1));
        none = hosted(new Drawn((double[]) null));
        zeros = hosted(new Zeros());
        setting = hosted(new Setting());
        same = hosted(new Drawn(0, 0, 0, 1, 0.5, 1));
    }

    private static Block hosted(Block block) {
        block.mcc$modern = LegacyBlockAdapter.create(block).block();
        return block;
    }

    private static BlocksLevel level(Block block) throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of(AT, ((net.minecraft.world.level.block.Block) block.mcc$modern).defaultBlockState())).withServer().withWorldData();
    }

    /** A player north of the block, who looks south at {@code x}, {@code y} of its cell. */
    private static net.minecraft.world.entity.player.Player looker(BlocksLevel level, double x, double y) {
        var player = org.kylebeep.legacyconnector.AServerPlayer.source(level);
        player.setPos(3 + x, 70 + y - player.getEyeHeight(), 3);
        player.setYHeadRot(0);
        player.setXRot(0);
        return player;
    }

    private static HitResult.Type click(BlocksLevel level, double x, double y) {
        var player = looker(level, x, y);
        var eye = player.getEyePosition();
        return level.clip(new ClipContext(eye, eye.add(0, 0, 5), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player)).getType();
    }

    private static HitResult.Type shot(BlocksLevel level, double x, double y) throws ReflectiveOperationException {
        var arrow = Allocated.of(net.minecraft.world.entity.projectile.Arrow.class);
        var from = new net.minecraft.world.phys.Vec3(3 + x, 70 + y, 3.5);
        var step = new net.minecraft.world.phys.Vec3(0, 0, 3);
        Allocated.set(arrow, net.minecraft.world.entity.Entity.class, "position", from);
        Allocated.set(arrow, net.minecraft.world.entity.Entity.class, "deltaMovement", step);
        return level.clip(new ClipContext(from, from.add(step), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                new EntityCollisionContext(false, 0, ItemStack.EMPTY, f -> false, arrow) {})).getType();
    }

    @Test
    void everyKindIsClickedAndShotByItsBounds() throws ReflectiveOperationException {
        for (Block block : new Block[] {smaller, larger, beside, none, zeros, setting, same}) {
            var level = level(block);
            String name = block == smaller ? "smaller" : block == larger ? "larger" : block == beside ? "beside" : block == none ? "none" : block == zeros ? "zeros"
                    : block == setting ? "setting" : "same";
            assertEquals(HitResult.Type.BLOCK, click(level, 0.1, 0.4), name + ": a click at its edge");
            assertEquals(HitResult.Type.MISS, click(level, 0.5, 0.8), name + ": a click over its bounds");
            assertEquals(HitResult.Type.BLOCK, shot(level, 0.1, 0.4), name + ": an arrow at its edge");
            assertEquals(HitResult.Type.MISS, shot(level, 0.5, 0.8), name + ": an arrow over its bounds");
        }
    }

    private static net.minecraft.world.phys.shapes.VoxelShape drawn(Block block) throws ReflectiveOperationException {
        var level = level(block);
        return ((DrawnWhole) block.mcc$modern).mcc$drawnWhole(level, AT, looker(level, 0.5, 0.25));
    }

    private static void near(AABB expected, AABB box) {
        assertEquals(0, new net.minecraft.world.phys.Vec3(expected.minX, expected.minY, expected.minZ).distanceTo(new net.minecraft.world.phys.Vec3(box.minX, box.minY, box.minZ)), 1e-6);
        assertEquals(0, new net.minecraft.world.phys.Vec3(expected.maxX, expected.maxY, expected.maxZ).distanceTo(new net.minecraft.world.phys.Vec3(box.maxX, box.maxY, box.maxZ)), 1e-6);
    }

    @Test
    void theOutlineIsTheSelectionBox() throws ReflectiveOperationException {
        near(new AABB(0.3, 0, 0.3, 0.7, 0.3, 0.7), drawn(smaller).bounds());
        near(new AABB(0, 0, 0, 2, 1, 1), drawn(larger).bounds());
        near(new AABB(1, 0, 0, 2, 1, 1), drawn(beside).bounds());
        assertNull(drawn(same), "the shape that is clicked");
        assertNull(drawn(setting), "the shape that is clicked");
    }

    @Test
    void anEmptyBoxOrNoneIsNotDrawn() throws ReflectiveOperationException {
        for (Block block : new Block[] {none, zeros}) assertTrue(((LegacyBlockAdapter) block.mcc$modern).hidesOutline(level(block), AT));
        for (Block block : new Block[] {smaller, larger, beside, setting, same}) assertFalse(((LegacyBlockAdapter) block.mcc$modern).hidesOutline(level(block), AT));
    }
}
