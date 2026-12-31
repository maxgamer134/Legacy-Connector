package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.BlocksLevel;

/** What lava does at a block of the water material and at another one; the hosts of both versions are asked the same. */
public final class LavaOnOldWaterCheck {
    private static final BlockPos LAVA = new BlockPos(3, 60, 3), BESIDE = LAVA.east(), BELOW = LAVA.below();

    private LavaOnOldWaterCheck() {}

    public static void of(BlockState wet, BlockState dry) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of(BESIDE, wet, BELOW, wet)).writable();
        for (int thickness = 0; thickness < 16; thickness++) {
            var lava = Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, thickness).getFluidState();
            assertEquals(thickness <= 4, LavaOnOldWater.meets(level, BESIDE, lava), "level " + thickness);
            assertSame(thickness == 0 ? Blocks.OBSIDIAN : Blocks.COBBLESTONE, LavaOnOldWater.turnsTo(lava).getBlock());
        }
        assertTrue(LavaOnOldWater.hardensBelow(level, BELOW, wet));
        assertSame(Blocks.STONE, level.getBlockState(BELOW).getBlock());

        level.put(BESIDE, dry);
        assertFalse(LavaOnOldWater.meets(level, BESIDE, Blocks.LAVA.defaultBlockState().getFluidState()));
        level.put(BELOW, dry);
        assertFalse(LavaOnOldWater.hardensBelow(level, BELOW, dry));
        assertSame(dry, level.getBlockState(BELOW));
    }
}
