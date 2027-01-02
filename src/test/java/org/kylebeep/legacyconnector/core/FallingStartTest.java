package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** 1.12.2 and before: a falling block stands until the first tick of its entity, which ends when another block stands there by then. */
class FallingStartTest {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    private static BlocksLevel sandInTheAir() throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of(AT, Blocks.SAND.defaultBlockState())).withWorldData().withServer().writable();
    }

    private static void firstTicks(BlocksLevel level, FallingBlockEntity falling, Block then, boolean goesOn) {
        assertSame(Blocks.SAND, level.getBlockState(AT).getBlock(), "the block stands until the entity ticks");
        assertEquals(AT, falling.blockPosition());
        if (then != null) level.put(AT, then.defaultBlockState());
        assertEquals(goesOn, FallingStart.firstTick(falling));
        assertEquals(!goesOn, falling.isRemoved());
        assertSame(goesOn ? Blocks.AIR : then, level.getBlockState(AT).getBlock());
        level.put(AT, Blocks.STONE.defaultBlockState());
        if (goesOn) assertTrue(FallingStart.firstTick(falling), "only its first tick looks at the block");
    }

    private static legacyconnector.v1_12_2.net.minecraft.world.World world1122(BlocksLevel level) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
    }

    private static final legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos AT_1122 =
            new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(AT.getX(), AT.getY(), AT.getZ());

    /** An update tick of 1.12.2's own falling block, with what the block's own code does after it. */
    private static FallingBlockEntity tick1122(BlocksLevel level, Runnable after) {
        var world = world1122(level);
        new legacyconnector.v1_12_2.net.minecraft.block.BlockFalling().updateTick(world, AT_1122, world.getBlockState(AT_1122), new Random(0));
        var falling = (FallingBlockEntity) level.added.getLast();
        after.run();
        legacyconnector.v1_12_2.net.minecraft.block.BlockFalling.mcc$updateTickOver();
        return falling;
    }

    /** A falling block entity a 1.12.2 mod makes itself. */
    private static FallingBlockEntity spawn1122(BlocksLevel level) {
        var world = world1122(level);
        world.spawnEntity(new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFallingBlock(world, AT.getX() + 0.5D, AT.getY(), AT.getZ() + 0.5D,
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.SAND.getDefaultState()));
        return (FallingBlockEntity) level.added.getLast();
    }

    /** BlockFalling takes the block at once there; the entity's first tick must not take what has come to its place since. */
    @Test
    void aBlockOf1122Falls() throws ReflectiveOperationException {
        var level = sandInTheAir();
        var falling = tick1122(level, () -> {});
        assertTrue(level.getBlockState(AT).isAir());
        level.put(AT, Blocks.WATER.defaultBlockState());
        assertTrue(FallingStart.firstTick(falling), "water ran into the place it left");
        assertFalse(falling.isRemoved());
        assertSame(Blocks.WATER, level.getBlockState(AT).getBlock());
        level.put(AT, Blocks.SAND.defaultBlockState());
        assertTrue(FallingStart.firstTick(falling));
        assertSame(Blocks.SAND, level.getBlockState(AT).getBlock(), "only its first tick looks at the block");
    }

    /** Written in the same update tick: BlockFalling ends the entity, and what was written stays. */
    @Test
    void aBlockOf1122WhoseTickBuildsInItsPlaceEndsOnce() throws ReflectiveOperationException {
        var level = sandInTheAir();
        var falling = tick1122(level, () -> world1122(level).setBlockState(AT_1122, legacyconnector.v1_12_2.net.minecraft.init.Blocks.MYCELIUM.getDefaultState(), 2));
        assertTrue(falling.isRemoved());
        assertFalse(FallingStart.firstTick(falling));
        assertSame(Blocks.MYCELIUM, level.getBlockState(AT).getBlock());
        assertEquals(1, level.added.size());
    }

    /** Written after the update tick, before the entity's first tick: only the first tick sees it. */
    @Test
    void aBlockOf1122WhosePlaceIsTakenLaterDoesNotFall() throws ReflectiveOperationException {
        var level = sandInTheAir();
        var falling = tick1122(level, () -> {});
        level.put(AT, Blocks.MYCELIUM.defaultBlockState());
        assertFalse(falling.isRemoved());
        assertFalse(FallingStart.firstTick(falling));
        assertTrue(falling.isRemoved());
        assertSame(Blocks.MYCELIUM, level.getBlockState(AT).getBlock());
    }

    /** A falling entity would hang where the loaded chunk ticks none: the block is put down at once, as in generation. */
    @Test
    void whereNoEntityTicksTheBlockDropsAtOnce() throws ReflectiveOperationException {
        var level = sandInTheAir();
        level.stillEntities = true;
        level.put(AT.below(3), Blocks.STONE.defaultBlockState());
        var world = world1122(level);
        new legacyconnector.v1_12_2.net.minecraft.block.BlockFalling().updateTick(world, AT_1122, world.getBlockState(AT_1122), new Random(0));
        assertTrue(level.added.isEmpty());
        assertTrue(level.getBlockState(AT).isAir());
        assertSame(Blocks.SAND, level.getBlockState(AT.below(2)).getBlock());
    }

    @Test
    void anEntityA1122ModMakesTakesItsBlockOnItsFirstTick() throws ReflectiveOperationException {
        var level = sandInTheAir();
        firstTicks(level, spawn1122(level), null, true);
    }

    @Test
    void anEntityA1122ModMakesEndsWhenItsPlaceChanged() throws ReflectiveOperationException {
        var level = sandInTheAir();
        firstTicks(level, spawn1122(level), Blocks.MYCELIUM, false);
    }

    /** The game's update tick and the mod's own entity for one block: the first took it, the second finds none and ends. */
    @Test
    void oneBlockOf1122FallsOnce() throws ReflectiveOperationException {
        var level = sandInTheAir();
        var second = new FallingBlockEntity[1];
        var first = tick1122(level, () -> second[0] = spawn1122(level));
        assertTrue(FallingStart.firstTick(first));
        assertFalse(FallingStart.firstTick(second[0]));
        assertFalse(first.isRemoved());
        assertTrue(second[0].isRemoved());
    }

    @Test
    void anEntityWithATimeOfItsOwnLeavesTheBlock() throws ReflectiveOperationException {
        var level = sandInTheAir();
        var falling = spawn1122(level);
        falling.time = 1;
        level.put(AT, Blocks.STONE.defaultBlockState());
        assertTrue(FallingStart.firstTick(falling));
        assertFalse(falling.isRemoved());
        assertSame(Blocks.STONE, level.getBlockState(AT).getBlock());
    }

    /** 1.7.10's constructor sets yOffset to half the height (0.98) and the box at posY - yOffset: a block that falls from y starts at y + 0.01, not in the block above. */
    @Test
    void oneOf1710StartsWhereItsBlockStood() throws ReflectiveOperationException {
        var level = sandInTheAir();
        var modern = FallingBlockEntity.fall(level, AT.above(9), Blocks.SAND.defaultBlockState());
        var world = new legacyconnector.v1_7_10.net.minecraft.world.World(level) {};
        var legacy = (EntityFallingBlock) EntityBridge.construct(modern, () -> new EntityFallingBlock(world, AT.getX() + 0.5D, AT.getY() + 0.5D, AT.getZ() + 0.5D,
                BlockBridge.legacyBlock(Blocks.SAND.defaultBlockState()), 0));
        assertEquals(AT.getY() + 0.01D, modern.getY(), 1.0E-6);
        assertEquals(modern.getY(), modern.yo, 1.0E-6);
        assertEquals(AT, modern.getStartPos());
        assertEquals(AT.getY() + 0.5D, Entity.mcc$get$posY(legacy), 1.0E-6);
        assertEquals(AT.getY() + 0.5D, Entity.mcc$get$prevPosY(legacy), 1.0E-6);
        // the block it takes is the one its middle is in, wherever in it a mod starts it
        modern.setPos(AT.getX() + 0.5D, AT.getY() - 0.19D, AT.getZ() + 0.5D);
        assertTrue(FallingStart.firstTick(modern));
        assertTrue(level.getBlockState(AT).isAir());
        // on a block 7/8 high it lies in the place above, on half a block in the block's own
        modern.setPos(3.5D, 60.875D, 5.5D);
        assertEquals(new BlockPos(3, 61, 5), FallingStart.place(modern, modern.blockPosition()));
        modern.setPos(3.5D, 60.5D, 5.5D);
        assertEquals(new BlockPos(3, 60, 5), FallingStart.place(modern, modern.blockPosition()));
    }

    @Test
    void aViewOf1710HasItsPositionInTheMiddle() throws ReflectiveOperationException {
        var modern = FallingBlockEntity.fall(sandInTheAir(), AT, Blocks.SAND.defaultBlockState());
        var view = new EntityFallingBlock(modern);
        assertEquals(AT.getY() + 0.49D, Entity.mcc$get$posY(view), 1.0E-6);
        assertEquals(AT.getY(), Entity.mcc$get$boundingBox(view).minY, 1.0E-6);
        view.setPosition(1.5D, 80.5D, 2.5D);
        assertEquals(80.01D, modern.getY(), 1.0E-6);
        assertEquals(80.5D, Entity.mcc$get$posY(view), 1.0E-6);
    }

    @Test
    void theModernFallingBlockIsLeftAlone() throws ReflectiveOperationException {
        var level = sandInTheAir();
        var falling = FallingBlockEntity.fall(level, AT, Blocks.SAND.defaultBlockState());
        assertTrue(FallingStart.firstTick(falling));
        assertFalse(falling.isRemoved());
        falling.setPos(3.5D, 60.875D, 5.5D);
        assertEquals(new BlockPos(3, 60, 5), FallingStart.place(falling, falling.blockPosition()));
    }
}
