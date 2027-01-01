package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.WorldPositions;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import testmod1122.OwnTrace1122;

/** 1.12.2's {@code World.rayTraceBlocks} went on to the next cell where a block's {@code collisionRayTrace} answered null, and gave back the first answer as it was. */
class OwnTrace1122Test {
    private static OwnTrace1122.OneWay oneWay;
    private static Block wall;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        oneWay = hosted(new OwnTrace1122.OneWay(), "oneway");
        wall = hosted(new Block(Material.ROCK), "wall");
    }

    private static <B extends Block> B hosted(B legacy, String name) {
        legacy.setRegistryName(new ResourceLocation("owntrace", name));
        legacy.mcc$modern = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        return legacy;
    }

    private static BlockState state(Block block) {
        return ((net.minecraft.world.level.block.Block) block.mcc$modern).defaultBlockState();
    }

    private static RayTraceResult trace(double from, double to, boolean onlyBoxes) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of(new BlockPos(3, 70, 5), state(oneWay), new BlockPos(3, 70, 7), state(wall), new BlockPos(3, 70, 3), state(wall)))
                .withWorldData().withServer();
        return WorldBridge1122.wrap((net.minecraft.world.level.Level) level).rayTraceBlocks(new Vec3d(3.5, 70.5, from), new Vec3d(3.5, 70.5, to), false, onlyBoxes, false);
    }

    @Test
    void theLineGoesOnWhereTheBlockAnswersNull() throws ReflectiveOperationException {
        for (boolean onlyBoxes : new boolean[] {false, true}) {
            var hit = trace(4.5, 9.5, onlyBoxes);
            assertNotNull(hit);
            assertEquals(7.0, hit.hitVec.z, 1e-6);
        }
    }

    @Test
    void theBlocksOwnHitIsTheResult() throws ReflectiveOperationException {
        for (boolean onlyBoxes : new boolean[] {false, true}) {
            var hit = trace(6.5, 1.5, onlyBoxes);
            assertNotNull(hit);
            assertSame(oneWay.last, hit);
            assertEquals(4, hit.subHit);
            assertEquals(5.5, hit.hitVec.z, 1e-6);
        }
    }

    /** What the crosshair is on is the object the block made, for the highlight event and {@code getPickBlock}: mods cast it to a class of their own. */
    @Test
    void theCrosshairHasTheBlocksOwnObject() throws Exception {
        var level = BlocksLevel.of(Map.of(new BlockPos(3, 70, 5), state(oneWay), new BlockPos(3, 70, 7), state(wall))).withWorldData().withServer();
        var own = Legacy1122BlockHostBase.class.cast(oneWay.mcc$modern).mcc$core().ownHit(level, met(new BlockPos(3, 70, 5), 5.5), new Vec3(3.5, 70.5, 9));
        assertSame(oneWay.last, own);
        assertEquals(4, own.subHit);
        assertEquals(5.5, own.hitVec.z, 1e-6);
        assertNull(((Legacy1122BlockHostBase) wall.mcc$modern).mcc$core().ownHit(level, met(new BlockPos(3, 70, 7), 8), new Vec3(3.5, 70.5, 9)), "a plain one says it all");
    }

    /** A block on a ship is stored far away: its own trace runs there, and the point it found is given where it shows in the world. */
    @Test
    void theHitOfABlockOnAShipIsInTheWorld() throws Exception {
        var level = BlocksLevel.of(Map.of(new BlockPos(3, 70, 5), state(oneWay))).withWorldData().withServer();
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
            var hit = new net.minecraft.world.phys.BlockHitResult(new Vec3(1003.5, 90.5, 5.5), net.minecraft.core.Direction.SOUTH, new BlockPos(3, 70, 5), false);
            var own = Legacy1122BlockHostBase.class.cast(oneWay.mcc$modern).mcc$core().ownHit(level, hit, new Vec3(1003.5, 90.5, 9));
            assertSame(oneWay.last, own);
            assertEquals(1003.5, own.hitVec.x, 1e-6);
            assertEquals(90.5, own.hitVec.y, 1e-6);
            assertEquals(5.5, own.hitVec.z, 1e-6);
        } finally {
            WorldPositions.register(null);
        }
    }

    private static net.minecraft.world.phys.BlockHitResult met(BlockPos pos, double z) {
        return new net.minecraft.world.phys.BlockHitResult(new Vec3(3.5, 70.5, z), net.minecraft.core.Direction.SOUTH, pos, false);
    }

    /** The game's arrow asked the block along its step: it flies through from the north and sticks at the plate from the south. */
    @Test
    void anArrowAsksTheBlock() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of(new BlockPos(3, 70, 5), state(oneWay))).withWorldData().withServer();
        assertEquals(HitResult.Type.MISS, shot(level, 4.5, 3).getType());
        var hit = shot(level, 6.5, -3);
        assertEquals(HitResult.Type.BLOCK, hit.getType());
        assertEquals(5.5, hit.getLocation().z, 1e-6);
    }

    private static HitResult shot(BlocksLevel level, double z, double step) throws ReflectiveOperationException {
        var arrow = Allocated.of(net.minecraft.world.entity.projectile.Arrow.class);
        var from = new Vec3(3.5, 70.5, z);
        var way = new Vec3(0, 0, step);
        Allocated.set(arrow, net.minecraft.world.entity.Entity.class, "position", from);
        Allocated.set(arrow, net.minecraft.world.entity.Entity.class, "deltaMovement", way);
        return level.clip(new ClipContext(from, from.add(way), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                new EntityCollisionContext(false, 0, ItemStack.EMPTY, f -> false, arrow) {}));
    }
}
