package legacyconnector.v1_12_2.net.minecraftforge.fluids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A classic fluid block's material and spawn answer, and the fluid made with an overlay and a colour. */
class FluidBlockAndFluidAnswers1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    private static final class Pool extends BlockFluidClassic {
        boolean solid;
        EnumFacing asked;

        Pool(Fluid fluid) {
            super(fluid, Material.WATER);
        }

        @Override public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
            asked = side;
            return solid;
        }
    }

    @Test
    void theBlockKeepsItsMaterial() {
        var block = new BlockFluidClassic(new Fluid("answers_material_fluid", null, null), Material.LAVA);
        assertSame(Material.LAVA, block.blockMaterial);
    }

    /** Vanilla's rule, which the fluid classes keep: mobs spawn where the block's top side is solid. */
    @Test
    void mobsSpawnOnItOnlyWhenItsTopIsSolid() {
        var pool = new Pool(new Fluid("answers_spawn_fluid", null, null));
        var state = pool.getDefaultState();
        assertFalse(pool.canCreatureSpawn(state, null, BlockPos.ORIGIN, EntityLiving.SpawnPlacementType.ON_GROUND));
        assertEquals(EnumFacing.UP, pool.asked);
        pool.solid = true;
        assertTrue(pool.canCreatureSpawn(state, null, BlockPos.ORIGIN, EntityLiving.SpawnPlacementType.ON_GROUND));
    }

    /** Forge's (name, still, flowing, overlay, java.awt.Color) constructor. Looked up by reflection so that its absence fails only this test. */
    @Test
    void aFluidCanBeMadeWithAnOverlayAndAnAwtColour() throws Exception {
        var constructor = Fluid.class.getConstructor(String.class, ResourceLocation.class, ResourceLocation.class, ResourceLocation.class,
                java.awt.Color.class);
        var colour = new java.awt.Color(0x12, 0x34, 0x56);
        ResourceLocation still = new ResourceLocation("testmod:still"), flowing = new ResourceLocation("testmod:flowing"),
                overlay = new ResourceLocation("testmod:overlay");
        Fluid fluid = constructor.newInstance("answers_overlay_fluid", still, flowing, overlay, colour);
        assertEquals(colour.getRGB(), fluid.getColor());
        assertSame(still, fluid.getStill());
        assertSame(flowing, fluid.getFlowing());
        assertSame(overlay, fluid.getOverlay());
    }
}
