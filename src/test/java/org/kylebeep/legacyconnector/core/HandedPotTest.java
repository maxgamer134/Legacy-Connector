package org.kylebeep.legacyconnector.core;

import static net.minecraft.world.ItemInteractionResult.CONSUME;
import static net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
import static net.minecraft.world.ItemInteractionResult.SUCCESS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's pot over the game's (the lapis block here) gets the plants the game's does not take, and nothing else changes. */
class HandedPotTest {
    private static final BlockPos AT = new BlockPos(1, 65, 1);
    private BlocksLevel level;

    @BeforeEach
    void start() throws ReflectiveOperationException {
        GameForTests.boot();
        level = BlocksLevel.of(Map.of(AT, Blocks.FLOWER_POT.defaultBlockState())).writable();
        HandedPot.set(Blocks.LAPIS_BLOCK::defaultBlockState);
    }

    @AfterEach
    void end() {
        HandedPot.set(null);
    }

    private Block there() {
        return level.getBlockState(AT).getBlock();
    }

    @Test
    void aPlantOnlyTheModTakes() {
        assertEquals(SUCCESS, HandedPot.use(PASS_TO_DEFAULT_BLOCK_INTERACTION, new ItemStack(Items.SUNFLOWER), level.getBlockState(AT), level, AT, mods -> {
            assertEquals(Blocks.LAPIS_BLOCK, there(), "the mod's block is asked where it stands");
            return SUCCESS;
        }));
        assertEquals(Blocks.LAPIS_BLOCK, there());
    }

    @Test
    void whatNeitherTakesLeavesThePot() {
        assertEquals(PASS_TO_DEFAULT_BLOCK_INTERACTION, HandedPot.use(PASS_TO_DEFAULT_BLOCK_INTERACTION, new ItemStack(Items.STONE), level.getBlockState(AT), level, AT,
                mods -> PASS_TO_DEFAULT_BLOCK_INTERACTION));
        assertEquals(Blocks.FLOWER_POT, there());
        assertThrows(IllegalStateException.class, () -> HandedPot.use(PASS_TO_DEFAULT_BLOCK_INTERACTION, new ItemStack(Items.STONE), level.getBlockState(AT), level, AT, mods -> {
            throw new IllegalStateException();
        }));
        assertEquals(Blocks.FLOWER_POT, there(), "a mod's error too");
    }

    @Test
    void theGamesAnswerStands() {
        java.util.function.Function<net.minecraft.world.level.block.state.BlockState, net.minecraft.world.ItemInteractionResult> never = mods -> {
            throw new AssertionError("asked");
        };
        var state = level.getBlockState(AT);
        assertEquals(SUCCESS, HandedPot.use(SUCCESS, new ItemStack(Items.POPPY), state, level, AT, never));
        assertEquals(CONSUME, HandedPot.use(CONSUME, new ItemStack(Items.POPPY), Blocks.POTTED_POPPY.defaultBlockState(), level, AT, never));
        assertEquals(PASS_TO_DEFAULT_BLOCK_INTERACTION, HandedPot.use(PASS_TO_DEFAULT_BLOCK_INTERACTION, ItemStack.EMPTY, state, level, AT, never));
        assertEquals(PASS_TO_DEFAULT_BLOCK_INTERACTION,
                HandedPot.use(PASS_TO_DEFAULT_BLOCK_INTERACTION, new ItemStack(Items.STONE), Blocks.POTTED_POPPY.defaultBlockState(), level, AT, never));
        HandedPot.set(null);
        assertEquals(PASS_TO_DEFAULT_BLOCK_INTERACTION, HandedPot.use(PASS_TO_DEFAULT_BLOCK_INTERACTION, new ItemStack(Items.STONE), state, level, AT, never));
    }
}
