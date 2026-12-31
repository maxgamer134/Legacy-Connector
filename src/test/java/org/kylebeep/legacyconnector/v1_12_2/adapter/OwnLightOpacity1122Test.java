package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The light a 1.12.2 block takes, asked through its modern block as the game's light engine does. */
class OwnLightOpacity1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    /** A full block one sees through. */
    private static class Glass extends Block {
        Glass() { super(Material.GLASS); }
        @Override public boolean isOpaqueCube(IBlockState state) { return false; }
    }

    /** An opaque cube, but only once its constructor has run. */
    private static class LateCube extends Block {
        private final boolean opaque;
        LateCube() { super(Material.ROCK); opaque = true; }
        @Override public boolean isOpaqueCube(IBlockState state) { return opaque; }
    }

    private static int light(Block legacy, String name) {
        legacy.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("ownlight", name));
        var modern = new Legacy1122PlainBlock(legacy, legacy instanceof Glass ? BlockBehaviour.Properties.of().noOcclusion() : BlockBehaviour.Properties.of());
        legacy.mcc$modern = modern;
        BlockState state = modern.defaultBlockState();
        return state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    @Test
    void aFullSeeThroughBlockLetsAllLightThrough() {
        assertEquals(0, light(new Glass(), "glass"), "the game's own rule says 1 for this shape");
    }

    @Test
    void whatTheModSetCounts() {
        assertEquals(3, light(new Glass().setLightOpacity(3), "dim"));
        assertEquals(15, light(new Glass().setLightOpacity(255), "dark"));
    }

    @Test
    void anOpaqueCubeGoesByItsNumberToo() {
        assertEquals(15, light(new Block(Material.ROCK), "stone"), "Block's constructor: 255");
        assertEquals(0, light(new Block(Material.ROCK).setLightOpacity(0), "open"));
        assertEquals(3, light(new Block(Material.ROCK).setLightOpacity(3), "dim_cube"));
        assertEquals(15, light(new Block(Material.ROCK).setLightOpacity(15), "closed"));
    }

    /** A cover block that takes light by what its tile entity holds. */
    private static class Cover extends legacyconnector.v1_12_2.net.minecraft.block.BlockContainer {
        int asked;
        Cover() { super(Material.IRON); }
        @Override public boolean isOpaqueCube(IBlockState state) { return false; }
        @Override public legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity createNewTileEntity(legacyconnector.v1_12_2.net.minecraft.world.World world, int meta) {
            return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity() {};
        }
        @Override public int getLightOpacity(IBlockState state, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            asked++;
            return 255;
        }
    }

    /** Without a world there is no tile entity to look at: the plain number, and the mod's method is not asked. */
    @Test
    void aBlockWithATileEntityIsAskedAtItsPlaceOnly() {
        var cover = new Cover();
        cover.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("ownlight", "cover"));
        var modern = new Legacy1122EntityBlock(cover, BlockBehaviour.Properties.of().noOcclusion());
        cover.mcc$modern = modern;
        BlockState state = modern.defaultBlockState();
        org.junit.jupiter.api.Assertions.assertTrue(((org.kylebeep.legacyconnector.core.PlacedOpacity) modern).mcc$opacityByPlace(state));
        assertEquals(0, state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
        assertEquals(0, cover.asked);
    }

    @Test
    void theNumberIsWhatTheConstructorSaw() {
        assertEquals(0, light(new LateCube(), "late"), "no opaque cube while Block's constructor asked");
    }
}
