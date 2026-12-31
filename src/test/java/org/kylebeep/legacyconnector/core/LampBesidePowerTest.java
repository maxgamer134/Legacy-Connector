package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.ScheduledTick;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** BlockRedstoneLight.onBlockAdded of 1.7.10 and 1.12.2: a lamp written beside power is lit at once, a lit one without power goes out. */
class LampBesidePowerTest {
    private static final BlockPos AT = new BlockPos(8, 70, 8);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class Ticks extends LevelTicks<Block> {
        Map<BlockPos, Long> asked;

        Ticks() {
            super(p -> true, null);
        }

        @Override
        public void schedule(ScheduledTick<Block> tick) {
            asked.put(tick.pos(), tick.triggerTick());
        }
    }

    private static Ticks ticks;

    private static BlocksLevel level(boolean power) throws ReflectiveOperationException {
        var level = BlocksLevel.of(power ? Map.of(AT.west(), Blocks.REDSTONE_BLOCK.defaultBlockState()) : Map.of()).withServer().withWorldData().writable();
        ticks = Allocated.of(Ticks.class);
        ticks.asked = new HashMap<>();
        Allocated.set(level, ServerLevel.class, "blockTicks", ticks);
        return level;
    }

    private static boolean lit(BlocksLevel level) {
        BlockState state = level.getBlockState(AT);
        assertTrue(state.is(Blocks.REDSTONE_LAMP));
        return state.getValue(RedstoneLampBlock.LIT);
    }

    private static void write1122(BlocksLevel level, legacyconnector.v1_12_2.net.minecraft.block.Block lamp) {
        org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level).setBlockState(
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(AT), lamp.getDefaultState(), 3);
    }

    private static void write1710(BlocksLevel level, legacyconnector.v1_7_10.net.minecraft.block.Block lamp) {
        level.writes = true;
        legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level).setBlock(8, 70, 8, lamp, 0, 3);
    }

    @Test
    void besidePower() throws ReflectiveOperationException {
        var level = level(true);
        write1122(level, legacyconnector.v1_12_2.net.minecraft.init.Blocks.REDSTONE_LAMP);
        assertTrue(lit(level), "1.12.2");
    }

    @Test
    void besidePower1710() throws ReflectiveOperationException {
        var level = level(true);
        write1710(level, legacyconnector.v1_7_10.net.minecraft.init.Blocks.redstone_lamp);
        assertTrue(lit(level), "1.7.10");
    }

    @Test
    void withoutPower() throws ReflectiveOperationException {
        var level = level(false);
        write1122(level, legacyconnector.v1_12_2.net.minecraft.init.Blocks.REDSTONE_LAMP);
        assertFalse(lit(level));
        write1122(level, legacyconnector.v1_12_2.net.minecraft.init.Blocks.LIT_REDSTONE_LAMP);
        assertFalse(lit(level), "1.12.2 put it out at once");
        assertEquals(Map.of(), ticks.asked);
    }

    @Test
    void withoutPower1710() throws ReflectiveOperationException {
        var level = level(false);
        write1710(level, legacyconnector.v1_7_10.net.minecraft.init.Blocks.lit_redstone_lamp);
        assertTrue(lit(level));
        assertEquals(Map.of(AT, 4L), ticks.asked, "1.7.10 after four ticks");
    }
}
