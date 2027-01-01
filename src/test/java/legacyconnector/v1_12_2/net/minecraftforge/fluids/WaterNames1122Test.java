package legacyconnector.v1_12_2.net.minecraftforge.fluids;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge named water and lava after their blocks. */
class WaterNames1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void theirKeysAreTheBlocks() {
        assertEquals("fluid.tile.water", FluidRegistry.WATER.getUnlocalizedName());
        assertEquals("fluid.tile.lava", FluidRegistry.LAVA.getUnlocalizedName());
        assertEquals("water", FluidRegistry.WATER.getName());
    }

    @Test
    void theyShowTheBlocksNames() {
        assertEquals(I18n.translateToLocal("tile.water.name"), FluidRegistry.WATER.getLocalizedName(new FluidStack(FluidRegistry.WATER, 1)));
        assertEquals(I18n.translateToLocal("tile.lava.name"), FluidRegistry.LAVA.getLocalizedName(new FluidStack(FluidRegistry.LAVA, 1)));
        assertEquals("Water", new FluidStack(FluidRegistry.WATER, 1).getLocalizedName());
        assertEquals("Lava", new FluidStack(FluidRegistry.LAVA, 1).getLocalizedName());
    }

    @Test
    void waterHasItsOverlay() {
        assertEquals("minecraft:blocks/water_overlay", String.valueOf(FluidRegistry.WATER.getOverlay()));
        assertNull(FluidRegistry.LAVA.getOverlay());
    }
}
