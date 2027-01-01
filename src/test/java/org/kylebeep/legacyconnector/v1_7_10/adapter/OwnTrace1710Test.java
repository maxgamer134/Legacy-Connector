package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.WorldPositions;

/**
 * 1.7.10's {@code World.func_147447_a} walked the line cell by cell and asked each block for its {@code collisionRayTrace} (whose default sets the bounds for
 * the position first): null went on to the next cell, the first answer was the result, as the block made it. The numbers are worked out from that.
 */
class OwnTrace1710Test {
    /** Two posts at the west and the east side of the cell with nothing between them. */
    static class Posts extends Block {
        MovingObjectPosition last;
        boolean box = true;

        Posts() {
            super(Material.rock);
        }

        @Override
        public MovingObjectPosition collisionRayTrace(World world, int x, int y, int z, Vec3 start, Vec3 end) {
            MovingObjectPosition best = null;
            for (int i = 0; i < 2; i++) {
                setBlockBounds(i * 0.75F, 0, 0, i * 0.75F + 0.25F, 1, 1);
                MovingObjectPosition hit = super.collisionRayTrace(world, x, y, z, start, end);
                if (hit == null) continue;
                hit.subHit = i;
                best = hit;
                break;
            }
            return last = best;
        }

        @Override
        public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            return box ? AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1) : null;
        }
    }

    /** A plate a quarter high that is a full block when it stands on another one. */
    static class Plate extends Block {
        Plate() {
            super(Material.rock);
        }

        @Override
        public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
            setBlockBounds(0, 0, 0, 1, world.getBlock(x, y - 1, z) == this ? 1 : 0.25F, 1);
        }
    }

    /** A post in the middle of the cell; {@code resets}: the whole cube is put back before the answer, as many blocks with several parts do. */
    static class Post extends Block {
        boolean resets;

        Post() {
            super(Material.rock);
        }

        @Override
        public MovingObjectPosition collisionRayTrace(World world, int x, int y, int z, Vec3 start, Vec3 end) {
            setBlockBounds(0.375F, 0, 0.375F, 0.625F, 1, 0.625F);
            MovingObjectPosition hit = super.collisionRayTrace(world, x, y, z, start, end);
            if (resets) setBlockBounds(0, 0, 0, 1, 1, 1);
            return hit;
        }
    }

    private static final int Y = 70;
    private static Post post;
    private static Posts posts;
    private static Plate plate;
    private static Block wall, stairs;

    @BeforeAll
    static void boot() {
        GameForTests.living();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        posts = hosted(new Posts());
        plate = hosted(new Plate());
        post = hosted(new Post());
        wall = hosted(new Block(Material.rock) {});
        stairs = hosted(new testmod1710.BareKinds1710.Stairs(wall));
    }

    private static <B extends Block> B hosted(B block) {
        block.mcc$modern = LegacyBlockAdapter.create(block).block();
        return block;
    }

    private static BlockState state(Block block) {
        return ((net.minecraft.world.level.block.Block) block.mcc$modern).defaultBlockState();
    }

    /** {@code block} at z 5 and a wall behind it at z 7. */
    private static BlocksLevel level(Block block) throws ReflectiveOperationException {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        blocks.put(new BlockPos(3, Y, 5), state(block));
        blocks.put(new BlockPos(3, Y, 7), state(wall));
        return BlocksLevel.of(blocks).withServer();
    }

    private static MovingObjectPosition south(BlocksLevel level, double x, double y, boolean onlyBoxes) {
        return World.mcc$wrap(level).rayTraceBlocks(Vec3.createVectorHelper(3 + x, Y + y, 2.5), Vec3.createVectorHelper(3 + x, Y + y, 9.5), false, onlyBoxes, false);
    }

    /** What the crosshair is on is the object the block made, for the highlight event and {@code getPickBlock}: mods cast it to a class of their own. */
    @Test
    void theCrosshairHasTheBlocksOwnObject() throws ReflectiveOperationException {
        var level = level(posts);
        var hit = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(3.9, Y + 0.5, 5), net.minecraft.core.Direction.NORTH, new BlockPos(3, Y, 5), false);
        var own = ((LegacyBlockAdapter) posts.mcc$modern).mcc$core().ownHit(level, hit, new net.minecraft.world.phys.Vec3(3.9, Y + 0.5, 2.5));
        assertSame(posts.last, own);
        assertEquals(1, own.subHit);
        assertEquals(0, posts.getBlockBoundsMinX(), "the bounds are as before");
        assertNull(((LegacyBlockAdapter) wall.mcc$modern).mcc$core().ownHit(level, new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(3.5, Y + 0.5, 7),
                net.minecraft.core.Direction.NORTH, new BlockPos(3, Y, 7), false), new net.minecraft.world.phys.Vec3(3.5, Y + 0.5, 2.5)), "a plain one says it all");
    }

    /** A block on a ship is stored far away: its own trace runs there, and the point it found is given where it shows in the world. */
    @Test
    void theHitOfABlockOnAShipIsInTheWorld() throws ReflectiveOperationException {
        var level = level(posts);
        WorldPositions.register(new WorldPositions.Projector() {
            @Override
            public net.minecraft.world.phys.Vec3 project(net.minecraft.world.level.Level l, net.minecraft.world.phys.Vec3 at) {
                return at.add(1000, 20, 0);
            }

            @Override
            public net.minecraft.world.phys.Vec3 toFrame(net.minecraft.world.level.Level l, BlockPos anchor, net.minecraft.world.phys.Vec3 at) {
                return at.subtract(1000, 20, 0);
            }
        });
        try {
            var hit = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(1003.9, Y + 20.5, 5), net.minecraft.core.Direction.NORTH, new BlockPos(3, Y, 5), false);
            var own = ((LegacyBlockAdapter) posts.mcc$modern).mcc$core().ownHit(level, hit, new net.minecraft.world.phys.Vec3(1003.9, Y + 20.5, 2.5));
            assertSame(posts.last, own);
            assertEquals(3, own.blockX, "the block as it is stored");
            assertEquals(1003.9, own.hitVec.xCoord, 1e-6);
            assertEquals(Y + 20.5, own.hitVec.yCoord, 1e-6);
        } finally {
            WorldPositions.register(null);
        }
    }

    @Test
    void theBlocksOwnHitIsTheResult() throws ReflectiveOperationException {
        var hit = south(level(posts), 0.9, 0.5, false);
        assertNotNull(hit);
        assertSame(posts.last, hit, "as the block made it");
        assertEquals(1, hit.subHit);
        assertEquals(5, hit.blockZ);
        assertEquals(2, hit.sideHit);
        assertEquals(5.0, hit.hitVec.zCoord, 1e-9);
    }

    @Test
    void theLineGoesOnWhereTheBlockAnswersNull() throws ReflectiveOperationException {
        var hit = south(level(posts), 0.5, 0.5, false);
        assertNotNull(hit);
        assertEquals(7, hit.blockZ);
        assertEquals(7.0, hit.hitVec.zCoord, 1e-6);
    }

    @Test
    void aBlockWithoutACollisionBoxIsLeftOutWhenAsked() throws ReflectiveOperationException {
        var level = level(posts);
        posts.box = false;
        try {
            assertEquals(7, south(level, 0.9, 0.5, true).blockZ);
            assertEquals(5, south(level, 0.9, 0.5, false).blockZ);
        } finally {
            posts.box = true;
        }
        assertEquals(1, south(level, 0.9, 0.5, true).subHit);
    }

    @Test
    void theBoundsAreTheOnesSetForThePosition() throws ReflectiveOperationException {
        assertEquals(7, south(level(plate), 0.5, 0.5, false).blockZ, "over the plate");
        assertEquals(5, south(level(plate), 0.5, 0.2, false).blockZ, "against its side");
        var down = World.mcc$wrap(level(plate)).rayTraceBlocks(Vec3.createVectorHelper(3.5, Y + 2, 5.5), Vec3.createVectorHelper(3.5, Y - 1, 5.5));
        assertEquals(Y + 0.25, down.hitVec.yCoord, 1e-6);
        var stacked = BlocksLevel.of(Map.of(new BlockPos(3, Y, 5), state(plate), new BlockPos(3, Y - 1, 5), state(plate))).withServer();
        assertEquals(5, south(stacked, 0.5, 0.5, false).blockZ, "a full block on another plate");
    }

    @Test
    void nothingOnTheLineIsNull() throws ReflectiveOperationException {
        assertNull(south(BlocksLevel.of(Map.of(new BlockPos(3, Y, 5), state(posts))).withServer(), 0.5, 0.5, false));
    }

    private static HitResult shot(BlocksLevel level, double x) throws ReflectiveOperationException {
        return shot(level, x, net.minecraft.world.entity.projectile.Arrow.class);
    }

    private static HitResult shot(BlocksLevel level, double x, Class<? extends net.minecraft.world.entity.Entity> kind) throws ReflectiveOperationException {
        return shot(level, x, 3.5, kind);
    }

    private static HitResult shot(BlocksLevel level, double x, double z, Class<? extends net.minecraft.world.entity.Entity> kind) throws ReflectiveOperationException {
        var arrow = Allocated.of(kind);
        var from = new net.minecraft.world.phys.Vec3(3 + x, Y + 0.5, z);
        var step = new net.minecraft.world.phys.Vec3(0, 0, 3);
        Allocated.set(arrow, net.minecraft.world.entity.Entity.class, "position", from);
        Allocated.set(arrow, net.minecraft.world.entity.Entity.class, "deltaMovement", step);
        return level.clip(new ClipContext(from, from.add(step), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                new EntityCollisionContext(false, 0, ItemStack.EMPTY, f -> false, arrow) {}));
    }

    @Test
    void anArrowFliesBetweenThePosts() throws ReflectiveOperationException {
        assertEquals(HitResult.Type.MISS, shot(level(posts), 0.5).getType());
        assertEquals(5.0, shot(level(posts), 0.9).getLocation().z, 1e-6);
    }

    private static void endsAtThePost(boolean resets) throws ReflectiveOperationException {
        var level = level(post);
        post.resets = resets;
        try {
            for (var kind : java.util.List.of(net.minecraft.world.entity.projectile.Arrow.class, net.minecraft.world.entity.projectile.Snowball.class,
                    net.minecraft.world.entity.projectile.SmallFireball.class)) {
                assertEquals(5.375, shot(level, 0.5, 3.5, kind).getLocation().z, 1e-5, kind.getSimpleName());
                assertEquals(5.375, shot(level, 0.5, 5.1, kind).getLocation().z, 1e-5, kind.getSimpleName() + " from within the cell");
                assertEquals(HitResult.Type.MISS, shot(level, 0.2, 3.5, kind).getType(), kind.getSimpleName() + " beside the post");
            }
            assertEquals(5.375, south(level, 0.5, 0.5, false).hitVec.zCoord, 1e-6, "a mod's trace");
        } finally {
            post.resets = false;
        }
    }

    @Test
    void aFlightEndsAtThePartWhoseBoundsAreLeft() throws ReflectiveOperationException {
        endsAtThePost(false);
    }

    @Test
    void aFlightEndsAtTheHitWhenTheBoundsArePutBack() throws ReflectiveOperationException {
        endsAtThePost(true);
    }

    /** EntityArrow left out blocks without a collision box, EntityThrowable did not. */
    @Test
    void onlyThrownThingsMeetABlockWithoutACollisionBox() throws ReflectiveOperationException {
        var level = level(posts);
        posts.box = false;
        try {
            assertEquals(HitResult.Type.MISS, shot(level, 0.9).getType());
            assertEquals(5.0, shot(level, 0.9, net.minecraft.world.entity.projectile.Snowball.class).getLocation().z, 1e-6);
            assertEquals(HitResult.Type.MISS, shot(level, 0.5, net.minecraft.world.entity.projectile.Snowball.class).getType());
        } finally {
            posts.box = true;
        }
    }

    /** {@code BlockStairs.collisionRayTrace} asks its eighths: with metadata 0 the upper half is open at low x. A mod's stairs have it from the game's class. */
    @Test
    void aLinePassesTheOpenCornerOfAModsStairs() throws ReflectiveOperationException {
        for (boolean onlyBoxes : new boolean[] {false, true}) {
            var level = level(stairs);
            assertEquals(7, south(level, 0.25, 0.75, onlyBoxes).blockZ, "the wall behind");
            assertEquals(5, south(level, 0.75, 0.75, onlyBoxes).blockZ, "the step");
            assertEquals(5, south(level, 0.25, 0.25, onlyBoxes).blockZ, "the lower half");
        }
    }

    /** A player two blocks north of the cell, looking south at its middle or beside it. */
    private static net.minecraft.world.entity.player.Player looker(BlocksLevel level, double x) {
        var player = org.kylebeep.legacyconnector.AServerPlayer.source(level);
        player.setPos(3 + x, Y + 0.5 - player.getEyeHeight(), 3);
        player.setYHeadRot(0); // which a player is made with at random, and looks by
        player.setXRot(0);
        return player;
    }

    /** The click is where the block said the look meets it; the outline is drawn by the bounds, the whole cube when they were put back. */
    @Test
    void theLookEndsAtTheHit() throws ReflectiveOperationException {
        var at = new BlockPos(3, Y, 5);
        for (boolean resets : new boolean[] {false, true}) {
            var level = level(post).withWorldData();
            post.resets = resets;
            try {
                var player = looker(level, 0.5);
                var shape = level.getBlockState(at).getShape(level, at, net.minecraft.world.phys.shapes.CollisionContext.of(player));
                var eye = player.getEyePosition();
                var hit = shape.clip(eye, eye.add(0, 0, 5), at);
                assertNotNull(hit);
                assertEquals(5.375, hit.getLocation().z, 1e-5, "resets: " + resets);
                assertEquals(net.minecraft.core.Direction.NORTH, hit.getDirection());
                var drawn = ((org.kylebeep.legacyconnector.core.DrawnWhole) post.mcc$modern).mcc$drawnWhole(level, at, player);
                if (resets) assertEquals(new net.minecraft.world.phys.AABB(0, 0, 0, 1, 1, 1), drawn.bounds());
                else assertNull(drawn, "the outline is the shape that is clicked");
                var beside = looker(level, 0.2);
                assertEquals(true, level.getBlockState(at).getShape(level, at, net.minecraft.world.phys.shapes.CollisionContext.of(beside)).isEmpty(), "it looks past the post");
            } finally {
                post.resets = false;
            }
        }
    }
}
