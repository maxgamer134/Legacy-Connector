package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The ore dictionary names of the Thermal mods become common tags whole: a trailing "Sand" or "Shale" is part of the material, never a host rock. */
class OreDictThermalTagsTest {
    @Test
    void clathrateNamesKeepTheirMaterial() {
        assertEquals("c:ores/clathrate_oil_sand", OreDictBridge.tagFor("oreClathrateOilSand").toString());
        assertEquals("c:ores/clathrate_oil_shale", OreDictBridge.tagFor("oreClathrateOilShale").toString());
        assertEquals("c:ores/clathrate_redstone", OreDictBridge.tagFor("oreClathrateRedstone").toString());
        assertEquals("c:ores/clathrate_glowstone", OreDictBridge.tagFor("oreClathrateGlowstone").toString());
        assertEquals("c:ores/clathrate_ender", OreDictBridge.tagFor("oreClathrateEnder").toString());
        assertEquals("c:dusts/clathrate_oil_sand", OreDictBridge.tagFor("dustClathrateOilSand").toString());
        assertEquals("c:gems/clathrate_oil_sand", OreDictBridge.tagFor("gemClathrateOilSand").toString());
        assertEquals("c:ores/aluminum", OreDictBridge.tagFor("oreAluminum").toString());
    }

    /** 1.21 has no minecraft:music_discs any more; the discs are in NeoForge's tag. */
    @Test
    void recordsAreTheDiscsOfTheCommonTag() {
        assertEquals("c:music_discs", OreDictBridge.tagFor("record").toString());
        assertEquals("record", OreDictBridge.oreNameFor(net.minecraft.resources.Identifier.parse("c:music_discs")));
    }
}
