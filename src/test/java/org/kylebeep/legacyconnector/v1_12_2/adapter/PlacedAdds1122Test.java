package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.PlacedAdds;

/** Forge 1.12.2, Chunk.setBlockState and ForgeHooks.onPlaceItemIntoWorld: a block with a tile entity is added in the write, another one after the use; each once. */
class PlacedAdds1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static BlockState hosted(String name, boolean tile) {
        var legacy = new Block(Material.ROCK) {
            @Override
            public boolean hasTileEntity(IBlockState state) {
                return tile;
            }
        };
        legacy.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("placedadds", name));
        var modern = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        legacy.mcc$modern = modern;
        return modern.defaultBlockState();
    }

    @Test
    void aBlockWithATileEntityIsAddedInTheWriteOnly() {
        var state = hosted("tile", true);
        assertTrue(PlacedAdds.inWrite(state));
        assertFalse(PlacedAdds.afterUse(state));
    }

    @Test
    void anotherBlockIsAddedAfterTheUseOnly() {
        var state = hosted("plain", false);
        assertFalse(PlacedAdds.inWrite(state));
        assertTrue(PlacedAdds.afterUse(state));
    }

    @Test
    void theGamesOwnBlocksKeepTheirOrder() {
        for (var block : new net.minecraft.world.level.block.Block[] {Blocks.CHEST, Blocks.STONE, Blocks.RAIL}) {
            assertEquals("false true", PlacedAdds.inWrite(block.defaultBlockState()) + " " + PlacedAdds.afterUse(block.defaultBlockState()));
        }
    }
}
