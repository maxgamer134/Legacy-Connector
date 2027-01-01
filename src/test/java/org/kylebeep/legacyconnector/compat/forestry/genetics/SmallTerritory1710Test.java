package org.kylebeep.legacyconnector.compat.forestry.genetics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.forestry.api.apiculture.EnumBeeChromosome;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeGenome;
import net.minecraft.core.Vec3i;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.forestry.base.IBeeModifierBase;
import org.kylebeep.legacyconnector.compat.forestry.housing.Housings;

/** An old mod's bees with a territory of one block, or in a housing that makes it that small, still find the flower beside them. */
class SmallTerritory1710Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    private static Object of(int... size) {
        return ModernGenomes.modernValue(EnumBeeChromosome.TERRITORY, new LegacyAlleles.AreaAllele("test", "territory", "t" + size[0], size, false));
    }

    @Test
    void oneBlockIsTheBlocksAroundIt() {
        assertEquals(new Vec3i(3, 3, 3), of(1, 1, 1));
        assertEquals(new Vec3i(9, 6, 9), of(9, 6, 9), "the common territory stays");
        assertEquals(new Vec3i(15, 3, 15), of(15, 2, 15));
    }

    @Test
    void aHousingThatShrinksIt() {
        assertEquals(new Vec3i(3, 3, 3), Housings.modernModifier(shrink(0.1F)).modifyTerritory(null, new Vec3i(9, 6, 9)));
        assertEquals(new Vec3i(18, 12, 18), Housings.modernModifier(shrink(2)).modifyTerritory(null, new Vec3i(9, 6, 9)));
        assertEquals(Vec3i.ZERO, Housings.modernModifier(shrink(0)).modifyTerritory(null, new Vec3i(9, 6, 9)), "no territory stays none");
    }

    private static IBeeModifierBase shrink(float factor) {
        return new IBeeModifierBase() {
            @Override
            public float getTerritoryModifier(IBeeGenome genome, float current) {
                return current * factor;
            }
        };
    }
}
