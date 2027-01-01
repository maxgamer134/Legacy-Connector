package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.world.item.ArmorMaterials;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The holder of an armor material a 1.20.1 mod passes around as the interface it was: the entry it came from. */
class ArmorHolder1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aMaterialLeadsBackToItsEntry() {
        assertSame(ArmorMaterials.IRON, HolderCompat.holderOf(ArmorCompat.material(ArmorMaterials.IRON)));
        assertSame(ArmorMaterials.ARMADILLO, HolderCompat.holderOf(ArmorCompat.material(ArmorMaterials.ARMADILLO)), "one 1.20.1 had no constant for");
    }
}
