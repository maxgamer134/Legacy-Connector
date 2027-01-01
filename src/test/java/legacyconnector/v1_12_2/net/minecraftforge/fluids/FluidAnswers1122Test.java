package legacyconnector.v1_12_2.net.minecraftforge.fluids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.MapWorld1122;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** How full a fluid block is and which way its fluid goes. The numbers follow from the bytecode of Forge 1.12.2's fluid blocks (8 quanta to a block). */
class FluidAnswers1122Test {
    private static final BlockPos AT = new BlockPos(3, 60, 5);

    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    private static Fluid fluid(String name, int density) {
        var texture = new ResourceLocation("testmod", "blocks/" + name);
        return new Fluid(name, texture, texture).setDensity(density);
    }

    @Test
    void aFluidIsAsHighAsItsQuanta() throws Exception {
        var block = new BlockFluidClassic(fluid("answers_heavy", 1000), Material.WATER);
        var world = MapWorld1122.empty().put(AT, block.getStateFromMeta(3));
        assertEquals(5, block.getQuantaValue(world, AT));
        assertEquals(6.0F / 9.0F, block.getFilledPercentage((IBlockAccess) world, AT));
        assertEquals(6.0F / 9.0F, block.getFilledPercentage(world, AT));
        assertEquals(6.0F / 9.0F, block.getBlockLiquidHeight(world, AT, world.getBlockState(AT), Material.WATER));
    }

    @Test
    void aFluidUnderItselfIsFull() throws Exception {
        var block = new BlockFluidClassic(fluid("answers_falling", 1000), Material.WATER);
        var world = MapWorld1122.empty().put(AT, block.getStateFromMeta(3)).put(AT.up(), block.getStateFromMeta(1));
        assertEquals(5, block.getQuantaValue(world, AT), "its own quanta stay");
        assertEquals(1.0F, block.getFilledPercentage((IBlockAccess) world, AT));
        assertEquals(1.0F, block.getBlockLiquidHeight(world, AT, world.getBlockState(AT), Material.WATER));
        world.put(AT.up(), Blocks.STONE.getDefaultState()).put(AT.down(), block.getStateFromMeta(1));
        assertEquals(6.0F / 9.0F, block.getFilledPercentage(world, AT), "only the block it comes from counts");
    }

    @Test
    void aGasIsFilledFromAboveAndHasNoHeight() throws Exception {
        var block = new BlockFluidClassic(fluid("answers_gas", -500), Material.WATER);
        var world = MapWorld1122.empty().put(AT, block.getStateFromMeta(3));
        assertEquals(-6.0F / 9.0F, block.getFilledPercentage(world, AT));
        assertEquals(0.0F, block.getBlockLiquidHeight(world, AT, world.getBlockState(AT), Material.WATER));
        world.put(AT.down(), block.getStateFromMeta(0));
        assertEquals(-1.0F, block.getFilledPercentage(world, AT));
    }

    @Test
    void airHasNoQuantaAndAnotherBlockIsNoFluid() throws Exception {
        var block = new BlockFluidClassic(fluid("answers_none", 1000), Material.WATER);
        var world = MapWorld1122.empty();
        assertEquals(0, block.getQuantaValue(world, AT));
        assertEquals(-1, block.getQuantaValue(world.put(AT, Blocks.STONE.getDefaultState()), AT));
    }

    @Test
    void aBucketTakesWhatAFiniteBlockHolds() throws Exception {
        var block = new BlockFluidFinite(fluid("answers_finite", 1000), Material.WATER);
        var world = MapWorld1122.empty().put(AT, block.getStateFromMeta(3));
        assertEquals(4, block.getQuantaValue(world, AT));
        assertEquals(500, block.drain(world, AT, false).amount);
        assertEquals(1, world.states.size(), "asking takes nothing");
        assertEquals(500, block.drain(world, AT, true).amount);
        assertTrue(world.states.isEmpty());
        assertEquals(1000, block.drain(world.put(AT, block.getStateFromMeta(7)), AT, false).amount);
        assertEquals(125, block.drain(world.put(AT, block.getStateFromMeta(0)), AT, false).amount);
    }

    @Test
    void aBlocksOwnDensityCountsBeforeItsFluids() {
        assertTrue(fluid("answers_light", 0).isLighterThanAir());
        assertFalse(fluid("answers_dense", 1).isLighterThanAir());
        var fluid = fluid("answers_block", 1000);
        var block = new BlockFluidClassic(fluid, Material.WATER);
        assertFalse(fluid.isLighterThanAir());
        block.setDensity(-5);
        assertTrue(fluid.isLighterThanAir());
    }

    @Test
    void aFluidMadeWithAColour() {
        var texture = new ResourceLocation("testmod", "blocks/dye");
        assertEquals(0xFF102030, new Fluid("answers_dye", texture, texture, new java.awt.Color(0x10, 0x20, 0x30)).getColor());
        assertEquals(-1, new Fluid("answers_dye3", texture, texture).getColor());
    }
}
