package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import java.util.Map;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TwinOres1122;

/** Ore blocks the mod never registered in the ore dictionary are still recognised by their names (QuantumFlux's graphiteOre, issue 695). */
class TwinOresNameOnly1122Test {
    @Test
    void oreNamesGiveTheirMaterial() {
        assertEquals("Graphite", TwinOres1122.oreMaterial("tile.graphiteOre", "graphiteore"));
        assertEquals("Copper", TwinOres1122.oreMaterial("tile.oreCopper".replace("oreCopper", "copperOre"), "copper_ore"));
        assertEquals("Titanium", TwinOres1122.oreMaterial(null, "titaniumore"));
        assertEquals("Ruby", TwinOres1122.oreMaterial("tile.x", "ruby_ore_block"));
    }

    /** The item of a deepslate ore is drawn from what the ore's item draws, wherever that model was written (magenta before, #746). */
    @Test
    void theItemsModelIsTheOresOwn() {
        var item = Identifier.parse("metals:tin_ore_deepslate");
        assertEquals("metals:item/tin_ore", TwinOreAssets1122.baseModel(item, Map.of()));
        assertEquals("legacyconnector:item/legacy_inventory/metals/tin_ore", TwinOreAssets1122.baseModel(item,
                Map.of(Identifier.parse("metals:tin_ore"), Identifier.parse("legacyconnector:item/legacy_inventory/metals/tin_ore"))));
    }

    @Test
    void otherBlocksAreNoOres() {
        assertNull(TwinOres1122.oreMaterial("tile.energyCore", "energycore"));
        assertNull(TwinOres1122.oreMaterial("tile.storehouse", "storehouse"));
        assertNull(TwinOres1122.oreMaterial("tile.restore", "restore"));
        assertNull(TwinOres1122.oreMaterial("tile.ore", "ore"));
    }
}
