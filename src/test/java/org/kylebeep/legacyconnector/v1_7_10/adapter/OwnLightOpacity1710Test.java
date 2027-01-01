package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockSlab;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The light a 1.7.10 block takes, asked through its modern block as the game's light engine does. */
class OwnLightOpacity1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static class Cube extends Block {
        Cube() { super(Material.rock); }
    }

    /** An opaque cube, but only once its constructor has run. */
    private static class LateCube extends Block {
        private final boolean opaque;
        LateCube() { super(Material.rock); opaque = true; }
        @Override public boolean isOpaqueCube() { return opaque; }
    }

    /** Forge's opacity by place. */
    private static class ByPlace extends Cube {
        @Override public int getLightOpacity(IBlockAccess world, int x, int y, int z) { return 2; }
    }

    /** A cable that takes light once its tile entity holds foam. */
    private static class Cable extends legacyconnector.v1_7_10.net.minecraft.block.BlockContainer {
        int asked;
        Cable() { super(Material.iron); }
        @Override public boolean isOpaqueCube() { return false; }
        @Override public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int meta) {
            return new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity();
        }
        @Override public int getLightOpacity(IBlockAccess world, int x, int y, int z) {
            asked++;
            return 255;
        }
    }

    private static class Slab extends BlockSlab {
        Slab(boolean full) { super(full, Material.rock); }
        @Override public String func_150002_b(int meta) { return "slab"; }
    }

    private static BlockState state(Block legacy) {
        return LegacyBlockAdapter.create(legacy).block().defaultBlockState();
    }

    private static int light(Block legacy) {
        return state(legacy).getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    @Test
    void anOpaqueCubeGoesByItsNumber() {
        assertEquals(15, light(new Cube()), "Block's constructor: 255");
        assertEquals(1, light(new Cube().setLightOpacity(1)));
        assertEquals(0, light(new Cube().setLightOpacity(0)));
        assertEquals(15, light(new Cube().setLightOpacity(255)));
        assertEquals(2, light(new ByPlace()));
    }

    /** Without a world there is no tile entity to look at, so the block is not asked by place; the light engine's question goes past the kept number. */
    @Test
    void aBlockWithATileEntityIsAskedAtItsPlaceOnly() {
        var cable = new Cable();
        BlockState state = state(cable);
        assertEquals(0, ((org.kylebeep.legacyconnector.core.PlacedOpacity) state.getBlock()).mcc$opacityByPlace(state) ? 0 : 1);
        assertEquals(0, light(cable));
        assertEquals(0, cable.asked);
        assertFalse(((org.kylebeep.legacyconnector.core.PlacedOpacity) state(new ByPlace()).getBlock()).mcc$opacityByPlace(state(new ByPlace())), "by metadata only");
    }

    @Test
    void skyLightFallsThroughACubeThatTakesNone() {
        assertTrue(state(new Cube().setLightOpacity(0)).propagatesSkylightDown(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
        assertFalse(state(new Cube().setLightOpacity(1)).propagatesSkylightDown(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
        assertFalse(state(new Cube()).propagatesSkylightDown(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
    }

    @Test
    void theNumberIsWhatTheConstructorSaw() {
        assertEquals(0, light(new LateCube()), "no opaque cube while Block's constructor asked");
    }

    @Test
    void slabsStayAsTheyWere() {
        assertEquals(0, light(new Slab(false)), "lit by its neighbours");
        assertEquals(15, light(new Slab(true)));
    }
}
