package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;

/** The experience a break event of 1.13.2 to 1.20.1 starts with: Forge asked the player and the harvest event, never the block's own canHarvestBlock. */
class BreakEventExperienceTest {
    private static final class Picky extends Block {
        Picky() {
            super(BlockBehaviour.Properties.of());
        }

        @Override
        public boolean canHarvestBlock(BlockState state, BlockGetter level, BlockPos pos, Player player) {
            return false;
        }

        @Override
        public int getExpDrop(BlockState state, LevelAccessor level, BlockPos pos, BlockEntity tile, Entity breaker, ItemStack tool) {
            return 5;
        }
    }

    @Test
    void theBlocksOwnRuleIsNotAsked() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        var blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
        try {
            var at = new BlockPos(3, 70, -5);
            var state = new Picky().defaultBlockState();
            var level = BlocksLevel.of(Map.of(at, state)).withServer();
            level.madeTiles = new HashMap<>();
            assertEquals(5, BreakExperience.of(AServerPlayer.of(level, GameType.SURVIVAL), level, at, state));
        } finally {
            blocks.restore();
        }
    }

    private static final class OwnRule extends net.minecraft.world.level.block.DropExperienceBlock {
        OwnRule() {
            super(net.minecraft.util.valueproviders.ConstantInt.of(3), BlockBehaviour.Properties.of());
        }

        @Override
        public int getExpDrop(BlockState state, LevelAccessor level, BlockPos pos, BlockEntity tile, Entity breaker, ItemStack tool) {
            return 7;
        }
    }

    /** Forge's ores gave no experience to silk touch; a mod's ore that decides itself keeps its answer. */
    @Test
    void onlyTheGamesOreRuleLeavesSilkTouchToUs() throws Exception {
        GameForTests.boot();
        org.junit.jupiter.api.Assertions.assertTrue(BreakExperience.gameOre(net.minecraft.world.level.block.Blocks.COAL_ORE));
        org.junit.jupiter.api.Assertions.assertTrue(BreakExperience.gameOre(net.minecraft.world.level.block.Blocks.REDSTONE_ORE));
        org.junit.jupiter.api.Assertions.assertFalse(BreakExperience.gameOre(net.minecraft.world.level.block.Blocks.STONE));
        var blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
        try {
            org.junit.jupiter.api.Assertions.assertFalse(BreakExperience.gameOre(new OwnRule()));
        } finally {
            blocks.restore();
        }
    }
}
