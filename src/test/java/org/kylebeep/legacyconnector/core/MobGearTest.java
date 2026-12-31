package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;

/** What a mob that picks things up makes of the swords and armour of 1.7.10 and 1.12.2 mods. */
class MobGearTest {
    private static OpenItemRegistry items;
    private static Item[] swords, plates, others;

    @BeforeAll
    static void game() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        items = OpenItemRegistry.open();
        swords = new Item[] {old(new legacyconnector.v1_7_10.net.minecraft.item.ItemSword(legacyconnector.v1_7_10.net.minecraft.item.Item.ToolMaterial.IRON)),
                old(new legacyconnector.v1_12_2.net.minecraft.item.ItemSword(legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial.IRON))};
        plates = new Item[] {
                old(new legacyconnector.v1_7_10.net.minecraft.item.ItemArmor(legacyconnector.v1_7_10.net.minecraft.item.ItemArmor.ArmorMaterial.IRON, 0, 1)),
                old(new legacyconnector.v1_12_2.net.minecraft.item.ItemArmor(legacyconnector.v1_12_2.net.minecraft.item.ItemArmor.ArmorMaterial.IRON, 0,
                        legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.CHEST))};
        others = new Item[] {old(new legacyconnector.v1_7_10.net.minecraft.item.Item()), old(new legacyconnector.v1_12_2.net.minecraft.item.Item())};
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    private static Item old(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        return new LegacyItemAdapter(item, 0, new Item.Properties());
    }

    private static Item old(legacyconnector.v1_12_2.net.minecraft.item.Item item) {
        return new Legacy1122Item(item, 0, new Item.Properties());
    }

    @Test
    void theBetterSwordStays() {
        for (Item sword : swords) {
            assertEquals(MobGear.Answer.LEAVE, MobGear.compare(Items.WOODEN_SWORD, sword));
            assertEquals(MobGear.Answer.TAKE, MobGear.compare(sword, Items.WOODEN_SWORD));
            assertEquals(MobGear.Answer.EQUAL, MobGear.compare(sword, Items.IRON_SWORD));
            assertEquals(MobGear.Answer.TAKE, MobGear.compare(Items.DIAMOND_SWORD, sword));
            assertEquals(MobGear.Answer.TAKE, MobGear.compare(sword, Items.IRON_SHOVEL));
        }
    }

    @Test
    void theBetterPlateStays() {
        for (Item plate : plates) {
            assertEquals(MobGear.Answer.LEAVE, MobGear.compare(Items.LEATHER_CHESTPLATE, plate));
            assertEquals(MobGear.Answer.TAKE, MobGear.compare(plate, Items.LEATHER_CHESTPLATE));
            assertEquals(MobGear.Answer.EQUAL, MobGear.compare(Items.IRON_CHESTPLATE, plate));
        }
    }

    @Test
    void betweenEqualsWearAndTagDecide() {
        for (Item sword : swords) {
            var plain = new net.minecraft.world.item.ItemStack(Items.IRON_SWORD);
            var worn = new net.minecraft.world.item.ItemStack(Items.IRON_SWORD);
            worn.setDamageValue(7);
            var named = new net.minecraft.world.item.ItemStack(Items.IRON_SWORD);
            named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Sting"));
            var old = new net.minecraft.world.item.ItemStack(sword);
            assertEquals(false, MobGear.replacesEqual(plain, old));
            assertEquals(true, MobGear.replacesEqual(worn, old));
            assertEquals(false, MobGear.replacesEqual(old, worn));
            assertEquals(true, MobGear.replacesEqual(named, old));
            assertEquals(false, MobGear.replacesEqual(old, named));
        }
    }

    @Test
    void anythingElseIsLeft() {
        for (Item other : others) {
            assertEquals(MobGear.Answer.LEAVE, MobGear.compare(other, Items.WOODEN_SWORD));
            assertEquals(MobGear.Answer.TAKE, MobGear.compare(Items.WOODEN_SWORD, other));
        }
        assertNull(MobGear.compare(Items.WOODEN_SWORD, Items.IRON_SWORD), "the game's own things are the game's to weigh");
    }
}
