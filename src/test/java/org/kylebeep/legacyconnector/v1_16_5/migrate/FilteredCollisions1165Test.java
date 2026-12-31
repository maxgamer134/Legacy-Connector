package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.16's {@code level.noCollision(entity, box, filter)} as its bytecode asks (ICollisionReader.func_234865_b_, IEntityReader.func_230318_c_, VoxelShapeSpliterator). */
class FilteredCollisions1165Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final AABB BOX = new AABB(0, 0, 0, 1, 2, 1);

    /** The game's entity rules with a box and a solidity set by the test. */
    private static class Thing extends ItemFrame {
        private static int ids;
        boolean solid;

        private Thing() {
            super(null, null);
        }

        static Thing at(AABB box, boolean solid) {
            try {
                var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
                unsafe.setAccessible(true);
                Thing t = (Thing) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(Thing.class);
                t.setId(++ids); // two entities of one id are equal
                t.setBoundingBox(box);
                t.solid = solid;
                return t;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }

        @Override
        public boolean canBeCollidedWith() {
            return solid;
        }
    }

    /** A reader of blocks only. */
    private static class Blocks1 implements CollisionGetter {
        boolean blockInTheWay;
        final WorldBorder border = new WorldBorder();

        @Override
        public boolean noBlockCollision(Entity entity, AABB box) {
            return !blockInTheWay;
        }

        @Override
        public WorldBorder getWorldBorder() {
            return border;
        }

        @Override
        public BlockGetter getChunkForCollisions(int x, int z) {
            return null;
        }

        @Override
        public List<VoxelShape> getEntityCollisions(Entity entity, AABB box) {
            return List.of();
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return Blocks.AIR.defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return Fluids.EMPTY.defaultFluidState();
        }

        @Override
        public int getHeight() {
            return 256;
        }

        @Override
        public int getMinBuildHeight() {
            return 0;
        }
    }

    private static final class World extends Blocks1 implements EntityGetter {
        final List<Entity> entities = new ArrayList<>();

        @Override
        public List<Entity> getEntities(Entity except, AABB box, Predicate<? super Entity> filter) {
            return entities.stream().filter(e -> e != except && e.getBoundingBox().intersects(box) && filter.test(e)).toList();
        }

        @Override
        public <T extends Entity> List<T> getEntities(EntityTypeTest<Entity, T> test, AABB box, Predicate<? super T> filter) {
            throw new AssertionError("not asked by class");
        }

        @Override
        public List<? extends Player> players() {
            return List.of();
        }

        @Override
        public List<VoxelShape> getEntityCollisions(Entity entity, AABB box) {
            throw new AssertionError("1.21.1's own rule knows no filter");
        }

        @Override
        public boolean isUnobstructed(Entity entity, VoxelShape shape) {
            return true;
        }
    }

    @Test
    void theFilterIsAskedForEveryOtherEntityInTheBox() {
        World level = new World();
        Thing self = Thing.at(BOX, true), stand = Thing.at(BOX, false), boat = Thing.at(BOX, true), far = Thing.at(BOX.move(5, 0, 0), true);
        level.entities.addAll(List.of(self, stand, boat, far));
        List<Entity> asked = new ArrayList<>();
        assertTrue(Level1165.noCollision(level, self, BOX, e -> {
            asked.add(e);
            return false;
        }), "all of them left out");
        assertEquals(List.of(stand, boat), asked, "also one that is not solid; not itself, not one out of reach");
        assertFalse(Level1165.noCollision(level, self, BOX, e -> true), "the boat is in the way");
        assertTrue(Level1165.noCollision(level, self, BOX, e -> e != boat), "the other is not solid");
        level.entities.remove(boat);
        assertTrue(Level1165.noCollision(level, self, BOX, e -> true));
    }

    @Test
    void withoutAnEntityOnlySolidOnesCount() {
        World level = new World();
        level.entities.add(Thing.at(BOX, false));
        assertTrue(Level1165.noCollision(level, null, BOX, e -> true), "a dropped item is never in the way");
        level.entities.add(Thing.at(BOX, true));
        assertFalse(Level1165.noCollision(level, null, BOX, e -> true));
        assertTrue(Level1165.noCollision(level, null, BOX, e -> false));
        assertTrue(Level1165.solidFor(null, null).test(Thing.at(BOX, true)));
        assertFalse(Level1165.solidFor(null, null).test(Thing.at(BOX, false)), "the streams of collisions use the same rule");
    }

    @Test
    void aBlockIsInTheWayWhateverTheFilterSays() {
        World level = new World();
        level.blockInTheWay = true;
        level.entities.add(Thing.at(BOX, true));
        assertFalse(Level1165.noCollision(level, null, BOX, e -> {
            throw new AssertionError("the block was found first");
        }));
    }

    @Test
    void aBoxWithoutSizeMeetsNoEntity() {
        World level = new World();
        level.entities.add(Thing.at(BOX, true));
        assertTrue(Level1165.noCollision(level, null, new AABB(0.5, 0.5, 0.5, 0.5, 0.5, 0.5), e -> true));
    }

    /** "At the border" is within 1.0E-7 of it; exactly on it rounding decides, in 1.16.5 as now (IndirectMerger joins coordinates closer than that). */
    @Test
    void theBorderCountsForTheEntitysOwnBox() {
        World level = new World();
        level.border.setCenter(0, 0);
        level.border.setSize(20);
        AABB inside = new AABB(8, 0, 0, 9, 2, 1), touching = new AABB(9, 0, 0, 10 + 5.0E-8, 2, 1), in = new AABB(9.5, 0, 0, 10.5, 2, 1);
        assertTrue(Level1165.noCollision(level, Thing.at(inside, true), touching, e -> true), "the box asked about does not matter");
        assertFalse(Level1165.noCollision(level, Thing.at(touching, true), inside, e -> true), "at the border");
        assertTrue(Level1165.noCollision(level, Thing.at(in, true), inside, e -> true), "one in the border can leave it");
        assertTrue(Level1165.noCollision(level, null, touching, e -> true), "no entity, no border");
    }

    @Test
    void aReaderWithoutEntitiesHasNoneInTheWay() {
        Blocks1 chunks = new Blocks1();
        assertTrue(Level1165.noCollision(chunks, null, BOX, e -> true));
        chunks.blockInTheWay = true;
        assertFalse(Level1165.noCollision(chunks, null, BOX, e -> true));
    }
}
