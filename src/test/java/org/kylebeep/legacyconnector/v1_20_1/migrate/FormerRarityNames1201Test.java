package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;

/** An item a mod named after its own rarity had the rarity's declared constant in its id up to 0.6.2: a saved one is the item. */
class FormerRarityNames1201Test {
    static {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private RegistryAsItWas items;

    @BeforeEach
    void open() throws Exception {
        items = RegistryAsItWas.open(BuiltInRegistries.ITEM);
    }

    @AfterEach
    void takeOut() throws Exception {
        items.restore();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("formerrarity", path);
    }

    private static Item item(String path) {
        return Registry.register(BuiltInRegistries.ITEM, id(path), new Item(new Item.Properties()));
    }

    @Test
    void anItemNamedAfterARarityIsKnownUnderItsFormerName() {
        Item bag = item("bag_fr_gold"), pair = item("fr_gold_bag"), other = item("bag_fr_golden");
        LegacyRarityNames.aliasFormer(BuiltInRegistries.ITEM, "FORMERRARITY_FR_GOLD", "FR_GOLD");
        assertSame(bag, BuiltInRegistries.ITEM.get(id("bag_formerrarity_fr_gold")), "the item of an old chest");
        assertSame(pair, BuiltInRegistries.ITEM.get(id("formerrarity_fr_gold_bag")));
        assertSame(bag, BuiltInRegistries.ITEM.get(id("bag_fr_gold")));
        assertEquals(id("bag_formerrarity_fr_golden"), BuiltInRegistries.ITEM.resolve(id("bag_formerrarity_fr_golden")), "another word");
        assertSame(other, BuiltInRegistries.ITEM.get(id("bag_fr_golden")));
    }

    @Test
    void aThingThatHasTheNameKeepsIt() {
        item("bag_fr_gold");
        Item own = item("bag_formerrarity_fr_gold");
        LegacyRarityNames.aliasFormer(BuiltInRegistries.ITEM, "FORMERRARITY_FR_GOLD", "FR_GOLD");
        assertSame(own, BuiltInRegistries.ITEM.get(id("bag_formerrarity_fr_gold")));
    }
}
