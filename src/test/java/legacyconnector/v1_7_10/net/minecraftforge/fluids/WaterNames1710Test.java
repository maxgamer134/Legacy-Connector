package legacyconnector.v1_7_10.net.minecraftforge.fluids;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge named water and lava after their blocks. */
class WaterNames1710Test {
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
        assertEquals(StatCollector.translateToLocal("tile.water.name"), FluidRegistry.WATER.getLocalizedName());
        assertEquals(StatCollector.translateToLocal("tile.lava.name"), FluidRegistry.LAVA.getLocalizedName());
        assertEquals("Water", new FluidStack(FluidRegistry.WATER, 1).getLocalizedName());
        assertEquals("Lava", new FluidStack(FluidRegistry.LAVA, 1).getLocalizedName());
    }
}
