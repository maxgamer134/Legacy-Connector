package org.kylebeep.legacyconnector.compat.forestry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import legacyconnector.v1_7_10.forestry.api.apiculture.EnumBeeChromosome;
import legacyconnector.v1_7_10.forestry.api.genetics.AlleleManager;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.core.fluids.Fluids;
import legacyconnector.v1_7_10.forestry.core.genetics.alleles.AlleleHelper;
import legacyconnector.v1_7_10.forestry.core.genetics.alleles.EnumAllele;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.forestry.genetics.AlleleRegistry;
import org.kylebeep.legacyconnector.compat.forestry.genetics.LegacyAlleles;

/** Classes of Forestry 4 outside its API that mods with own bees use. */
class OldForestryClassesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theHelperFindsEveryBuiltInAllele() {
        var before = AlleleManager.alleleRegistry;
        AlleleRegistry registry = new AlleleRegistry();
        AlleleManager.alleleRegistry = registry;
        try {
            LegacyAlleles.registerBuiltins(registry);
            IAllele[] template = new IAllele[EnumBeeChromosome.values().length];
            AlleleHelper helper = AlleleHelper.instance;
            for (var v : EnumAllele.Speed.values()) helper.set(template, EnumBeeChromosome.SPEED, v);
            for (var v : EnumAllele.Lifespan.values()) helper.set(template, EnumBeeChromosome.LIFESPAN, v);
            for (var v : EnumAllele.Fertility.values()) helper.set(template, EnumBeeChromosome.FERTILITY, v);
            for (var v : EnumAllele.Flowering.values()) helper.set(template, EnumBeeChromosome.FLOWERING, v);
            for (var v : EnumAllele.Territory.values()) helper.set(template, EnumBeeChromosome.TERRITORY, v);
            for (var v : EnumAllele.Flowers.values()) helper.set(template, EnumBeeChromosome.FLOWER_PROVIDER, v);
            for (var v : EnumAllele.Tolerance.values()) helper.set(template, EnumBeeChromosome.HUMIDITY_TOLERANCE, v);
            assertEquals("forestry.speedFastest", template[EnumBeeChromosome.SPEED.ordinal()].getUID());
            assertEquals("forestry.toleranceDown5", template[EnumBeeChromosome.HUMIDITY_TOLERANCE.ordinal()].getUID());
            helper.set(template, EnumBeeChromosome.NOCTURNAL, true);
            assertEquals("forestry.boolTrue", template[EnumBeeChromosome.NOCTURNAL.ordinal()].getUID());
            assertThrows(IllegalArgumentException.class, () -> helper.set(template, EnumBeeChromosome.SPEED, EnumAllele.Fertility.LOW));
        } finally {
            AlleleManager.alleleRegistry = before;
        }
    }

    @Test
    void aFluidIsFoundByItsName() {
        Fluid mead = new Fluid("mead");
        FluidRegistry.registerFluid(mead);
        assertSame(FluidRegistry.getFluid("mead"), Fluids.MEAD.getFluid());
        assertEquals(250, Fluids.MEAD.getFluid(250).amount);
        assertEquals("bioethanol", Fluids.ETHANOL.getTag());
        assertNull(Fluids.JUICE.getFluid());
        FluidRegistry.registerFluid(new Fluid("forestry:fruit_juice"));
        assertSame(FluidRegistry.getFluid("forestry:fruit_juice"), Fluids.JUICE.getFluid(), "the name Forestry CE gave it");
    }

    @Test
    void everyFluidOfForestryFourHasItsRow() {
        // what Forestry CE registers; mead and milk it does not have
        var modern = java.util.Set.of("biomass", "crushed_ice", "ethanol", "experience", "fruit_juice", "honey", "liquid_glass", "seed_oil", "short_mead", "wax");
        for (Fluids fluid : Fluids.forestryFluids) {
            if (fluid == Fluids.MEAD || fluid == Fluids.MILK) continue;
            String row = LegacyFluidNames.NAMES.get(fluid.getTag());
            String byPath = fluid.getTag().equals("seedoil") ? "seed_oil" : fluid.getTag();
            assertEquals(true, modern.contains(row == null ? byPath : row.substring("forestry:".length())), fluid.getTag() + " -> " + row);
        }
    }

    @Test
    void aBranchIsKnownToTheRegistry() {
        var before = AlleleManager.alleleRegistry;
        AlleleRegistry registry = new AlleleRegistry();
        AlleleManager.alleleRegistry = registry;
        try {
            var factory = new org.kylebeep.legacyconnector.compat.forestry.genetics.Mutations.BeeFactory();
            var branch = factory.createBranch("magic", "Magica");
            // BranchBees of Forestry 4 puts "bees." before the name
            assertEquals("genus.bees.magic", branch.getUID());
            assertSame(branch, registry.getClassification("genus.bees.magic"));
            assertSame(branch, factory.createBranch("magic", "Magica"));
        } finally {
            AlleleManager.alleleRegistry = before;
        }
    }
}
