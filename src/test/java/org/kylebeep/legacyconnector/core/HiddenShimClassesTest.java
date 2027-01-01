package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.GameForTests;
import testentries.HiddenModClasses;
import testentries.HiddenShimClasses;

/** Forge's hooks of 1.7.10 and 1.12.2 on a mod's class that is not public: the original called them through the item, slot or entity class. */
class HiddenShimClassesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static Object call(Class<?> owner, String name, Class<?>[] types, Object... args) throws Exception {
        var method = owner.getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method.invoke(null, args);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void armourTellsItsColourTextureAndModel(boolean nested) throws Exception {
        ItemArmor armor = HiddenShimClasses.armor(nested);
        ItemStack stack = new ItemStack(armor);
        assertTrue(armor.hasOverlay(stack)); // the layer asks the item itself, as 1.12.2 did
        assertEquals(0x123456, armor.getColor(stack));
        assertEquals("hiddentest:textures/own.png", call(LayerArmorBase.class, "mcc$itemTexture",
                new Class<?>[] {ItemArmor.class, ItemStack.class, Entity.class, EntityEquipmentSlot.class, String.class}, armor, stack, null,
                EntityEquipmentSlot.CHEST, null));
        assertSame(HiddenShimClasses.MODEL, legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.getArmorModel(null, stack,
                EntityEquipmentSlot.CHEST, null));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void anEntityIsMade(boolean nested) {
        var type = HiddenShimClasses.mob(nested, null).getClass();
        var entry = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry(type, "hidden");
        assertNotNull(entry.newInstance(null));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aPatternSlotIsNoRealOne(boolean nested) throws Exception {
        assertEquals(true, call(org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu.class, "isPhantom",
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.inventory.Slot.class}, HiddenShimClasses.patternSlot(nested)));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void anIngredientBecomesItsStack(boolean nested) {
        var stack = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.stick);
        assertSame(stack, legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.mcc$ingredient(HiddenShimClasses.blockKey(nested, stack)));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void foodValuesAreMadeAndRead(boolean nested) throws Exception {
        var sites = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesFood.class;
        Class<?> type = HiddenModClasses.foodValues(nested, 0, 0).getClass();
        Object made = call(sites, "values", new Class<?>[] {Class.class, int.class, float.class}, type, 6, 0.5F);
        assertEquals(6, call(sites, "intOf", new Class<?>[] {Object.class, String.class, int.class}, made, "hunger", -1));
        assertEquals(0.5F, call(sites, "floatOf", new Class<?>[] {Object.class, String.class, float.class}, made, "saturation", -1F));
    }
}
