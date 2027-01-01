package org.kylebeep.legacyconnector.compat.forestry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerGrowthHelper;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerGrowthRule;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerRegistry;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.forestry.base.IFlowerProviderBase;
import org.kylebeep.legacyconnector.compat.forestry.genetics.FlowerProviders;

/** A bee of today's Forestry plants a 1.7.10 mod's flowers by the rules of the flower registry, whatever the mod's flower provider does itself. */
class LegacyFlowerType1710Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void theRulesOfTheTypeAreAsked() {
        var registry = new FlowerProviders.Registry();
        List<String> asked = new ArrayList<>();
        registry.registerGrowthRule(new IFlowerGrowthRule() {
            @Override
            public boolean growFlower(IFlowerGrowthHelper helper, String type, World world, int x, int y, int z) {
                asked.add(type + " " + x + " " + y + " " + z);
                return true;
            }

            @Override
            public boolean growFlower(IFlowerRegistry r, String type, World world, IIndividual individual, int x, int y, int z) {
                return false;
            }
        }, new String[] {"test.flowers"});
        var provider = new IFlowerProviderBase() {
            @Override public String getFlowerType() { return "test.flowers"; }
        };
        assertTrue(new LegacyForestryPlugin.LegacyFlowerType("test.flowers", provider, registry).grow(null, 1, 2, 3));
        assertEquals(List.of("test.flowers 1 2 3"), asked);
    }
}
