package org.kylebeep.legacyconnector.v1_12_2.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.InvocationTargetException;
import legacyconnector.v1_12_2.net.minecraft.block.BlockRedstoneWire;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArmorStand;
import legacyconnector.v1_12_2.net.minecraft.item.ItemLead;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import testmod1122.Cavern1122;

/** What stays behind when a mod's block fails in the middle of something, and what old code reaches while a chunk is made. */
class Interrupted1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aWireStillGivesPowerAfterANeighbourFailed() throws Exception {
        var wire = (BlockRedstoneWire) (Object) Blocks.REDSTONE_WIRE;
        var world = new Cavern1122(1L) {
            @Override
            public int isBlockIndirectlyGettingPowered(BlockPos pos) {
                throw new IllegalStateException("a mod's block");
            }
        };
        var update = BlockRedstoneWire.class.getDeclaredMethod("calculateCurrentChanges", World.class, BlockPos.class, BlockPos.class, IBlockState.class);
        update.setAccessible(true);
        var at = new BlockPos(1, 64, 1);
        var failed = assertThrows(InvocationTargetException.class, () -> update.invoke(wire, world, at, at, wire.getDefaultState()));
        assertInstanceOf(IllegalStateException.class, failed.getCause());
        var gives = BlockRedstoneWire.class.getDeclaredField("canProvidePower");
        gives.setAccessible(true);
        try {
            assertEquals(true, gives.get(wire));
        } finally {
            gives.set(wire, true); // the wire is the game's one, other tests use it
        }
    }

    /** A region's world whose level must not be asked for. */
    private static final class Made extends World {
        Made(LevelAccessor region) {
            super(region);
        }

        @Override
        public Level mcc$level() {
            throw new AssertionError("the real level was read during generation");
        }
    }

    @Test
    void theGamesItemsLeaveTheLevelAloneWhileAChunkIsMade() throws Exception {
        var world = new Made(GenRegionForTests.empty());
        var at = new BlockPos(5, 70, 5);
        assertEquals(EnumActionResult.PASS, new ItemArmorStand().onItemUse(null, world, at, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1F, 0.5F));
        assertEquals(EnumActionResult.PASS, new ItemLead().onItemUse(null, world, at, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1F, 0.5F));
    }

    /** A spawner that keeps one mob of its kind and asks it at each place, made before the chunk was begun. */
    @Test
    void aMobMadeBeforeReadsTheChunkBeingMade() throws Exception {
        var region = GenRegionForTests.empty();
        var level = new World(region.getLevel()) {};
        var mob = Allocated.of(EntityItem.class);
        Entity.mcc$set$world(mob, level);
        assertNull(mob.mcc$region());
        var before = World.mcc$enterRegion(region);
        try {
            assertSame(region, mob.mcc$region());
            var other = Allocated.of(EntityItem.class);
            Entity.mcc$set$world(other, new World(GenRegionForTests.empty().getLevel()) {});
            assertNull(other.mcc$region(), "a mob of another level");
        } finally {
            World.mcc$leaveRegion(before);
        }
        assertNull(mob.mcc$region());
    }

    /** The same spawner, its mob made during one step and asked in the next while the first one's region is still in memory. */
    @Test
    void aMobMadeInOneStepReadsTheNextOne() throws Exception {
        var first = GenRegionForTests.empty();
        var second = GenRegionForTests.empty();
        Allocated.set(second, GenRegionForTests.class, "level", first.getLevel());
        var mob = Allocated.of(EntityItem.class);
        Entity.mcc$set$world(mob, new World(first.getLevel()) {});
        Allocated.set(mob, Entity.class, "mcc$madeIn", new org.kylebeep.legacyconnector.core.worldgen.RegionRef(first));
        for (var step : new GenRegionForTests[] {first, second}) {
            var before = World.mcc$enterRegion(step);
            try {
                assertSame(step, mob.mcc$region());
            } finally {
                World.mcc$leaveRegion(before);
            }
        }
        var elsewhere = World.mcc$enterRegion(GenRegionForTests.empty());
        try {
            assertSame(first, mob.mcc$region(), "another level's step says nothing about this mob");
        } finally {
            World.mcc$leaveRegion(elsewhere);
        }
    }
}
