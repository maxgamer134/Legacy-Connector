package legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.api.Test;

/** Forge 1.7.10's own container is a mod container named "Forge" with an entry of level.dat. */
class RealForgeShapes1710Test {
    @Test
    void forgesOwnContainer() {
        Object forge = new legacyconnector.v1_7_10.net.minecraftforge.common.ForgeModContainer();
        var container = assertInstanceOf(legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer.class, forge);
        assertEquals("Forge", container.getModId());
        assertEquals("10.13.4.1614", container.getVersion());
        var data = assertInstanceOf(legacyconnector.v1_7_10.cpw.mods.fml.common.WorldAccessContainer.class, forge).getDataForWriting(null, null);
        assertEquals(true, data.hasNoTags());
    }

    @Test
    void onlyTheFluidANameStandsForIsTheDefault() {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var first = new legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid("realforge_brine");
        var second = new legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid("realforge_brine");
        legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.registerFluid(first);
        legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.registerFluid(second);
        assertEquals(true, legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.isFluidDefault(first));
        assertEquals(false, legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.isFluidDefault(second));
    }

    @Test
    void aStringOptionKeepsItsPattern(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        var config = new legacyconnector.v1_7_10.net.minecraftforge.common.config.Configuration(dir.resolve("shape.cfg").toFile());
        var pattern = java.util.regex.Pattern.compile("[a-z]+");
        config.getString("name", "general", "abc", "a name", pattern);
        assertEquals(pattern, config.get("general", "name", "abc").getValidationPattern());
    }
}
