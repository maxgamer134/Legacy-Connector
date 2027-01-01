package legacyconnector.v1_7_10.net.minecraftforge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Set;
import java.util.TreeSet;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeDictionary;
import legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager;
import legacyconnector.v1_7_10.net.minecraftforge.common.config.Property;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Answers of Forge 1.7.10's own classes that the layer had otherwise, read from Forge's bytecode. */
class ForgeAnswers1710Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void aSettingIsItsDefaultByWhatItSays() {
        Property number = new Property("p", "1.0", Property.Type.DOUBLE), flag = new Property("p", "TRUE", Property.Type.BOOLEAN);
        number.set("1");
        flag.set("true");
        assertTrue(number.isDefault());
        assertTrue(flag.isDefault());
        number.set("2");
        assertFalse(number.isDefault());
    }

    @Test
    void onlyAStillLiquidIsAFluid() {
        assertSame(FluidRegistry.WATER, FluidRegistry.lookupFluidForBlock(Blocks.water));
        assertSame(FluidRegistry.LAVA, FluidRegistry.lookupFluidForBlock(Blocks.lava));
        assertNull(FluidRegistry.lookupFluidForBlock(Blocks.flowing_water));
        assertNull(FluidRegistry.lookupFluidForBlock(Blocks.flowing_lava));
    }

    @Test
    void aFluidHasItsNameOnlyWhenItIsTheRegisteredOne() {
        Fluid first = new Fluid("answers_named"), second = new Fluid("answers_named");
        assertNull(FluidRegistry.getFluidName(first));
        FluidRegistry.registerFluid(first);
        assertEquals("answers_named", FluidRegistry.getFluidName(first));
        assertNull(FluidRegistry.getFluidName(second));
    }

    @Test
    void theGamesBiomesHaveTheTypesForgeGaveThem() {
        assertEquals(Set.of("COLD", "RIVER", "SNOWY"), types(BiomeGenBase.frozenRiver));
        assertEquals(Set.of("HOT", "DRY", "SANDY"), types(BiomeGenBase.desert));
        assertTrue(BiomeDictionary.isBiomeOfType(BiomeGenBase.frozenRiver, BiomeDictionary.Type.FROZEN));
        assertTrue(BiomeDictionary.isBiomeOfType(BiomeGenBase.desert, BiomeDictionary.Type.DESERT));
    }

    private static Set<String> types(BiomeGenBase biome) {
        var names = new TreeSet<String>();
        for (var type : BiomeDictionary.getTypesForBiome(biome)) names.add(type.name());
        return names;
    }

    @Test
    void aProviderTypeNobodyRegisteredHasNoDimensions() {
        int type = 7431;
        assertTrue(DimensionManager.registerProviderType(type, legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface.class, false));
        DimensionManager.registerDimension(7432, type);
        assertArrayEquals(new int[] {7432}, DimensionManager.unregisterProviderType(type));
        assertEquals(0, DimensionManager.unregisterProviderType(type).length, "it is not there any more");
        DimensionManager.unregisterDimension(7432);
    }
}
