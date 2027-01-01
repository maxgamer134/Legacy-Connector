package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockFlowerPot;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFlowerPot;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.HandedPot;
import org.kylebeep.legacyconnector.core.SwappedSignals;

/** What a comparator reads from the game's blocks when a mod registered its own over them. */
class SwappedSignals1122Test {
    private static final net.minecraft.core.BlockPos AT = new net.minecraft.core.BlockPos(5, 64, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void restore() {
        HandedPot.set(null);
        SwappedSignals.setPots(null);
        VanillaSwap1122.forget(Blocks.BOOKSHELF);
    }

    private static int read(BlockState state, int game) throws ReflectiveOperationException {
        return SwappedSignals.value(state, BlocksLevel.withTiles(Map.of(AT, state), false), AT, game);
    }

    private static boolean adopt(String path, Block block) {
        block.setRegistryName("minecraft", path);
        return VanillaSwap1122.adoptBlock(Registries1122.BLOCKS.getValue(new ResourceLocation("minecraft", path)), block);
    }

    /** A pot with a signal for each plant, which it reads from the tile entity of the pot. */
    static class Pot extends BlockFlowerPot {
        @Override
        public boolean hasComparatorInputOverride(IBlockState state) {
            return true;
        }

        @Override
        public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
            var plant = state.getBlock() == this && world.getTileEntity(pos) instanceof TileEntityFlowerPot tile ? tile.getFlowerItemStack() : null;
            return plant == null ? -1 : plant.isEmpty() ? 0 : plant.getItem().getRegistryName().getPath().equals("red_flower") ? 7 + plant.getMetadata() : 1;
        }
    }

    @Test
    void theGamesPotsGiveTheSignalOfTheModsPot() throws Exception {
        assertFalse(SwappedSignals.has(Blocks.POTTED_POPPY.defaultBlockState(), false));
        assertFalse(adopt("flower_pot", new Pot()));
        assertTrue(SwappedSignals.has(Blocks.POTTED_POPPY.defaultBlockState(), false));
        assertTrue(SwappedSignals.has(Blocks.FLOWER_POT.defaultBlockState(), false));
        assertFalse(SwappedSignals.has(Blocks.STONE.defaultBlockState(), false));
        assertEquals(0, read(Blocks.FLOWER_POT.defaultBlockState(), 0));
        assertEquals(7, read(Blocks.POTTED_POPPY.defaultBlockState(), 0));
        assertEquals(8, read(Blocks.POTTED_BLUE_ORCHID.defaultBlockState(), 0));
        assertEquals(1, read(Blocks.POTTED_CACTUS.defaultBlockState(), 0));
    }

    @Test
    void aPotThatSaysNothingLeavesThemAlone() {
        adopt("flower_pot", new BlockFlowerPot() {});
        assertFalse(SwappedSignals.has(Blocks.POTTED_POPPY.defaultBlockState(), false));
    }

    /** A block without a tile entity; its base class answers 0. */
    static class Shelf extends Block {
        Shelf() {
            super(Material.WOOD);
        }

        @Override
        public boolean hasComparatorInputOverride(IBlockState state) {
            return state.getBlock() == this || super.hasComparatorInputOverride(state);
        }

        @Override
        public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
            return pos.getY() - 60 + super.getComparatorInputOverride(state, world, pos);
        }
    }

    @Test
    void aBlockWithoutATileEntityIsAskedToo() throws Exception {
        BlockState shelf = Blocks.BOOKSHELF.defaultBlockState();
        assertTrue(adopt("bookshelf", new Shelf()));
        assertTrue(SwappedSignals.has(shelf, false));
        assertEquals(4, read(shelf, 0));
        VanillaSwap1122.forget(Blocks.BOOKSHELF);
        assertFalse(SwappedSignals.has(shelf, false));
        assertEquals(3, read(shelf, 3));
    }

    /** What a mod asks the vanilla block meanwhile is vanilla's own answer, not the mod's again. */
    @Test
    void theModsQuestionBackGetsTheGamesAnswer() throws Exception {
        BlockState shelf = Blocks.BOOKSHELF.defaultBlockState();
        SwappedSignals.set(Blocks.BOOKSHELF, new SwappedSignals.Signal() {
            @Override
            public boolean has(BlockState state, boolean game) {
                return !SwappedSignals.has(state, game);
            }

            @Override
            public int value(BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, int game) {
                return 10 + SwappedSignals.value(state, level, pos, game);
            }
        });
        assertTrue(SwappedSignals.has(shelf, false));
        assertEquals(12, read(shelf, 2));
        assertEquals(12, read(shelf, 2));
    }
}
