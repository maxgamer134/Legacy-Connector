package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.TriState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge's canSustainPlant behind NeoForge's: only what a hook gives or changes is an answer. */
class PlantSoil1201Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        ImmediateWithBuffers1201Test.boot();
    }

    private static TriState ask(PlantSoil1201.Old old, BlockState soil) {
        return PlantSoil1201.ask(old, soil, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP, Blocks.OAK_SAPLING.defaultBlockState());
    }

    @Test
    void theBodyAloneLeavesTheDecisionToThePlant() {
        assertEquals(TriState.DEFAULT, ask(PlantSoil1201::body, Blocks.FARMLAND.defaultBlockState()));
        assertEquals(TriState.DEFAULT, ask(PlantSoil1201::body, Blocks.STONE.defaultBlockState()));
    }

    @Test
    void aHookThatCancelsDecidesEvenWithTheBodysAnswer() {
        assertEquals(TriState.TRUE, ask((s, l, p, f, i) -> true, Blocks.STONE.defaultBlockState()));
        assertEquals(TriState.TRUE, ask((s, l, p, f, i) -> true, Blocks.FARMLAND.defaultBlockState()));
        assertEquals(TriState.FALSE, ask((s, l, p, f, i) -> false, Blocks.FARMLAND.defaultBlockState()));
    }

    @Test
    void aHookThatChangesTheReturnedAnswerDecides() {
        assertEquals(TriState.TRUE, ask((s, l, p, f, i) -> !PlantSoil1201.body(s, l, p, f, i), Blocks.STONE.defaultBlockState()));
    }

    @Test
    void aHookMayAskAboutAnotherBlock() {
        PlantSoil1201.Old asks = (s, l, p, f, i) -> {
            assertEquals(TriState.DEFAULT, ask(PlantSoil1201::body, Blocks.FARMLAND.defaultBlockState()));
            return PlantSoil1201.body(s, l, p, f, i);
        };
        assertEquals(TriState.DEFAULT, ask(asks, Blocks.STONE.defaultBlockState()));
    }

    @Test
    void aSuperCallWithoutHooksGetsForgesRules() {
        var plant = MiddleCompat.plantable(Blocks.OAK_SAPLING.defaultBlockState());
        assertTrue(MiddleCompat.superCanSustainPlant(Blocks.STONE, Blocks.FARMLAND.defaultBlockState(), EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP, plant));
        assertFalse(MiddleCompat.superCanSustainPlant(Blocks.STONE, Blocks.STONE.defaultBlockState(), EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP, plant));
    }

    @Test
    void aModsOwnCallGetsForgesRules() {
        var plant = MiddleCompat.plantable(Blocks.OAK_SAPLING.defaultBlockState());
        assertTrue(PlantSoil1201.body(Blocks.FARMLAND.defaultBlockState(), EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP, plant));
        assertFalse(PlantSoil1201.body(Blocks.STONE.defaultBlockState(), EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP, plant));
    }
}
