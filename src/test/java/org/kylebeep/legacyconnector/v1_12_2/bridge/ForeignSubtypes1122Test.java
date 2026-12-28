package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;

/** 1.12.2 code tells the subtypes of a 1.7.10 mod's item apart, and shows such an item under a name. */
class ForeignSubtypes1122Test {
    private static org.kylebeep.legacyconnector.util.OpenItemRegistry items;
    private static LegacyItemAdapter ingot;
    private static LegacyItemAdapter dust;
    private static LegacyItemAdapter plain;

    @BeforeAll
    static void bootstrap() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        items = org.kylebeep.legacyconnector.util.OpenItemRegistry.open();
        var material = new legacyconnector.v1_7_10.net.minecraft.item.Item();
        material.setHasSubtypes(true);
        ingot = register(material, 0, "foreign_material");
        dust = register(material, 73, "foreign_material_73");
        plain = register(new legacyconnector.v1_7_10.net.minecraft.item.Item(), 0, "foreign_plain");
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    private static LegacyItemAdapter register(legacyconnector.v1_7_10.net.minecraft.item.Item item, int meta, String path) {
        var modern = new LegacyItemAdapter(item, meta, new net.minecraft.world.item.Item.Properties());
        item.mcc$variants.put(meta, modern);
        return Registry.register(BuiltInRegistries.ITEM, Identifier.fromNamespaceAndPath("testmod", path), modern);
    }

    @Test
    void theSubtypesOfAnotherVersionsItemAreSubtypes() {
        var first = Stacks1122.fromModern(new ItemStack(ingot));
        var other = Stacks1122.fromModern(new ItemStack(dust));
        assertSame(first.getItem(), other.getItem(), "one legacy item");
        assertTrue(first.getItem().getHasSubtypes(), "a recipe for one subtype must not take the others");
        assertEquals(0, first.getMetadata());
        assertEquals(73, other.getMetadata());
        assertSame(ingot, Stacks1122.toModern(first).getItem());
        assertSame(dust, Stacks1122.toModern(other).getItem());
    }

    /** A 1.12.2 machine that holds them still does after the world was opened again. */
    @Test
    void savedOnesComeBackAsTheirSubtype() {
        for (var item : new LegacyItemAdapter[] {ingot, dust, plain}) {
            var tag = Stacks1122.fromModern(new ItemStack(item, 2)).writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
            var back = Stacks1122.toModern(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(tag));
            assertSame(item, back.getItem(), tag.toString());
            assertEquals(2, back.getCount());
        }
    }

    @Test
    void anItemWithoutSubtypesHasNone() {
        assertFalse(Stacks1122.fromModern(new ItemStack(plain)).getItem().getHasSubtypes());
    }

    @Test
    void aStandInHasAKeyOfItsOwnAndTheModernName() {
        assertEquals("item.testmod.foreign_plain", Stacks1122.fromModern(new ItemStack(plain)).getUnlocalizedName());
        var copper = Stacks1122.fromModern(new ItemStack(net.minecraft.world.item.Items.COPPER_INGOT));
        assertFalse(copper.getUnlocalizedName().contains("null"), copper.getUnlocalizedName());
        assertEquals(net.minecraft.world.item.Items.COPPER_INGOT.getDescription().getString(), copper.getDisplayName());
    }
}
