package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge numbered a block's states when it was registered, and so asked the block: each state's metadata, then the state of each metadata in use. */
class StatesAtRegistration1122Test {
    private static final PropertyInteger STAGE = PropertyInteger.create("stage", 0, 5);

    private static final class Staged extends Block {
        final List<String> asked = new ArrayList<>();

        Staged() {
            super(Material.ROCK);
        }

        @Override
        public BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, new IProperty[] {STAGE});
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            int meta = state.getValue(STAGE) / 2;
            if (asked != null) asked.add("meta " + meta);
            return meta;
        }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            if (asked != null) asked.add("state " + meta);
            return getDefaultState().withProperty(STAGE, meta * 2);
        }
    }

    @BeforeAll
    static void boot() throws Exception {
        RegistryOverride1122Test.bootstrap();
    }

    @AfterAll
    static void freezeAgain() {
        RegistryOverride1122Test.freezeAgain();
    }

    @Test
    void theBlockIsAskedForItsNumbers() {
        List<String> all = List.of("meta 0", "meta 0", "meta 1", "meta 1", "meta 2", "meta 2", "state 0", "state 1", "state 2");
        Staged direct = new Staged();
        direct.asked.clear();
        Block.mcc$askStates(direct);
        assertEquals(all, direct.asked);

        Staged block = new Staged();
        block.setRegistryName(new ResourceLocation("lcstagedblock", "staged"));
        block.asked.clear();
        Registries1122.BLOCKS.register(block);
        assertTrue(java.util.Collections.indexOfSubList(block.asked, all) >= 0, block.asked.toString());
    }
}
