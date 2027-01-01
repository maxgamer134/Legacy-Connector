package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.PotionTypes;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionType;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code ForgeRegistry.getID} of something that is not registered: the number of the default entry where there is one (blocks, potion types), else -1. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class UnknownNumbers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        Registries1122R.registerVanillaPotionTypes();
    }

    @Test
    void anUnknownBlockHasTheNumberOfAir() {
        var unknown = new Block(Material.ROCK);
        assertEquals(0, Block.getIdFromBlock(Blocks.AIR));
        assertEquals(0, Block.getIdFromBlock(unknown));
        assertEquals(0, Block.getStateId(unknown.getDefaultState()));
        assertTrue(Block.getIdFromBlock(Blocks.STONE) > 0);
        assertEquals(-1, Block.BLOCK_STATE_IDS.get(unknown.getDefaultState()), "the map of states has no number for it");
        assertEquals(0, Block.BLOCK_STATE_IDS.get(Blocks.AIR.getDefaultState()));
    }

    /** The buffer of a generator keeps the state itself, number or not. */
    @Test
    void aGeneratorsBufferKeepsIt() {
        var state = new Block(Material.ROCK).getDefaultState();
        var primer = new ChunkPrimer();
        primer.setBlockState(1, 2, 3, state);
        assertSame(state, primer.getBlockState(1, 2, 3));
        assertTrue(primer.mcc$isSet(1, 2, 3));
    }

    @Test
    @SuppressWarnings("unchecked")
    void anUnknownPotionTypeHasTheNumberOfTheEmptyOne() {
        int empty = PotionType.REGISTRY.getIDForObject(PotionTypes.EMPTY);
        assertTrue(empty >= 0);
        assertEquals(empty, PotionType.REGISTRY.getIDForObject(new PotionType()));
    }

    @Test
    void anUnknownItemHasNone() {
        assertEquals(-1, Item.getIdFromItem(new Item()));
    }
}
