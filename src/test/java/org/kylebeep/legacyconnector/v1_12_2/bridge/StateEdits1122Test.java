package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.ImmutableMap;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer.StateImplementation;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A block whose 1.12.2 state a coremod changed is drawn by the changed answers; every other block by the modern ones. */
class StateEdits1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The state class with code of a coremod in it. */
    private static final class Edited extends StateImplementation {
        private final boolean opaque;

        Edited(Block block, boolean opaque) {
            super(block, ImmutableMap.of());
            this.opaque = opaque;
        }

        @Override
        public boolean isOpaqueCube() {
            return opaque;
        }

        @Override
        public boolean useNeighborBrightness() {
            return true;
        }

        @Override
        public float getAmbientOcclusionLightValue() {
            return 1.0F;
        }
    }

    /** As the copied code looks once Mixin has put it into the class. */
    private static final class WithHandlers {
        private void handler$zza000$mcc$tail$0$func_185914_p() {}

        private void handler$zza000$other$func_185916_f() {}
    }

    @Test
    void theStateClassDeclaresWhatCoremodsEdit() throws Exception {
        for (String name : List.of("isOpaqueCube", "useNeighborBrightness", "getAmbientOcclusionLightValue", "causesSuffocation")) StateImplementation.class.getDeclaredMethod(name);
        StateImplementation.class.getDeclaredMethod("doesSideBlockRendering", IBlockAccess.class, BlockPos.class, EnumFacing.class);
    }

    @Test
    void copiedCodeIsNoticed() {
        assertTrue(StateEdits1122.edited(WithHandlers.class, "func_185914_p"));
        assertFalse(StateEdits1122.edited(WithHandlers.class, "func_185916_f"), "a handler of somebody else");
        assertFalse(StateEdits1122.edited(StateImplementation.class, "func_185914_p"), "no coremod here");
    }

    @Test
    void anEditedStateAnswersForTheModernOne() {
        IBlockState stone = Blocks.STONE.getDefaultState(), open = new Edited(Blocks.STONE, false);
        assertTrue(stone.isOpaqueCube());
        assertFalse(StateEdits1122.solid(true, open));
        assertEquals(Boolean.FALSE, StateEdits1122.hides(open, null, BlockPos.ORIGIN, EnumFacing.UP), "the face beside it is drawn");
        assertEquals(1.0F, StateEdits1122.corners(0.2F, open));
        assertTrue(StateEdits1122.takesNeighborLight(open));
    }

    @Test
    void everyOtherStateLeavesItToTheModernGame() {
        IBlockState stone = Blocks.STONE.getDefaultState();
        for (boolean modern : new boolean[] {true, false}) assertEquals(modern, StateEdits1122.solid(modern, stone));
        assertNull(StateEdits1122.hides(stone, null, BlockPos.ORIGIN, EnumFacing.UP));
        assertEquals(0.5F, StateEdits1122.corners(0.5F, stone));
        assertFalse(StateEdits1122.takesNeighborLight(stone));
    }
}
