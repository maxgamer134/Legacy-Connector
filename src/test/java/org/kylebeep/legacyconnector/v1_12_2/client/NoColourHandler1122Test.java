package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.color.BlockColors;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.client.Minecraft;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** BlockColors of 1.12.2: -1 for a block without a handler, and its map colour from getColor (read from the bytecode). */
class NoColourHandler1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void minusOneAndTheMapColour() throws ReflectiveOperationException {
        try (var game = new RunningGame()) {
            var modern = new net.minecraft.client.color.block.BlockColors();
            modern.register((state, level, pos, tint) -> 0xFF80A755, net.minecraft.world.level.block.Blocks.BIRCH_LEAVES);
            Allocated.set(game.minecraft, Minecraft.class, "blockColors", modern);
            var colors = Allocated.of(BlockColors.class);
            Allocated.set(colors, BlockColors.class, "handlers", new java.util.IdentityHashMap<>());
            assertEquals(-1, colors.colorMultiplier(Blocks.STONE.getDefaultState(), null, null, 0));
            assertEquals(net.minecraft.world.level.material.MapColor.STONE.col, colors.getColor(Blocks.STONE.getDefaultState(), null, BlockPos.ORIGIN));
            assertEquals(0x80A755, Colors1122.modernBlockColor(
                    org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(net.minecraft.world.level.block.Blocks.BIRCH_LEAVES.defaultBlockState()), null, 0));
        }
    }
}
