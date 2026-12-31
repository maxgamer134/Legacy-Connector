package legacyconnector.v1_12_2.net.minecraftforge.fluids;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class FluidViews1122Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void theFluidMapsAreLiveAndReadOnly() {
        var fluids = FluidRegistry.getRegisteredFluids();
        var ids = FluidRegistry.getRegisteredFluidIDs();
        var fluid = new Fluid("viewtest_brine", new ResourceLocation("viewtest", "still"), new ResourceLocation("viewtest", "flow"));
        assertTrue(FluidRegistry.registerFluid(fluid));
        assertAll(
                () -> assertSame(fluid, fluids.get("viewtest_brine")),
                () -> assertTrue(ids.containsKey(fluid)),
                () -> assertThrows(UnsupportedOperationException.class, () -> fluids.remove("viewtest_brine")),
                () -> assertThrows(UnsupportedOperationException.class, ids::clear));
    }
}
