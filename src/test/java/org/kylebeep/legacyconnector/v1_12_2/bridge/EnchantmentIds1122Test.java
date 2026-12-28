package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.12.2 mods give their enchantments ids themselves; some gave the translation key ({@code setRegistryName(modid, getName())}). */
class EnchantmentIds1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1122Test.bootstrap();
    }

    private static Enchantment ench(String path, String name) {
        Enchantment e = new Enchantment(Enchantment.Rarity.COMMON, EnumEnchantmentType.WEAPON, new EntityEquipmentSlot[] {EntityEquipmentSlot.MAINHAND}) {};
        e.setName(name);
        e.setRegistryName(new ResourceLocation("enchidstest", path));
        Registries1122.ENCHANTMENTS.register(e);
        return e;
    }

    private static String id(Enchantment e) {
        return Enchantments1122.modernId(e.getRegistryName()).toString();
    }

    @Test
    void aTranslationKeyAsTheIdIsMadeReadable() {
        assertEquals("enchidstest:as_night_vision", id(ench("enchantment.as.nightvision", "as.nightVision")));
        assertEquals("enchidstest:witherarrow", id(ench("witherarrow", "enderio.witherarrow")), "an id the mod chose stays");
        assertEquals("minecraft:sharpness", Enchantments1122.modernId(new ResourceLocation("sharpness")).toString());
    }

    @Test
    void bothIdsLeadToTheEnchantmentAndTheFilesHaveTheNewOne() {
        Enchantment e = ench("enchantment.as.smelting", "as.smelting");
        var pack = new HashMap<String, Supplier<byte[]>>();
        Enchantments1122.contribute(pack);
        assertTrue(pack.containsKey("data/enchidstest/enchantment/as_smelting.json"), () -> "files: " + pack.keySet());
        int number = Enchantment.getEnchantmentID(e);
        assertEquals(number, StoredEnchantments1122.NAMES.legacy(net.minecraft.resources.Identifier.parse("enchidstest:as_smelting")));
        assertEquals(number, StoredEnchantments1122.NAMES.legacy(net.minecraft.resources.Identifier.parse("enchidstest:enchantment.as.smelting")));
        assertEquals("enchidstest:as_smelting", StoredEnchantments1122.NAMES.modern(number).toString());
    }

    /** Every stack from the game asks for its enchantments: the answer is looked up, and one registered after the first question is in it. */
    @Test
    void anEnchantmentRegisteredLaterIsFoundToo() {
        var names = StoredEnchantments1122.NAMES;
        var later = net.minecraft.resources.Identifier.parse("enchidstest:as_later");
        assertEquals(-1, names.legacy(later));
        assertEquals(Enchantment.getEnchantmentID(Enchantment.getEnchantmentByLocation("sweeping")),
                names.legacy(net.minecraft.resources.Identifier.withDefaultNamespace("sweeping_edge")));
        Enchantment e = ench("enchantment.as.later", "as.later");
        int number = Enchantment.getEnchantmentID(e);
        assertEquals(number, names.legacy(later));
        assertSame(names.modern(number), names.modern(number));
        assertSame(e, Enchantments1122.byId(later));
        assertEquals(-1, names.legacy(net.minecraft.resources.Identifier.withDefaultNamespace("mending_of_tomorrow")));
    }

    private static net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder(String id) {
        return net.minecraft.core.Holder.Reference.createStandAlone(new net.minecraft.core.HolderOwner<>() {},
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, net.minecraft.resources.Identifier.parse(id)));
    }

    /** 1.12.2 asked getTranslatedName(level) for the tooltip and drew every line but the first in grey. */
    @Test
    void anEnchantmentsOwnNameStandsGreyInTheTooltip() {
        Enchantment own = new Enchantment(Enchantment.Rarity.COMMON, EnumEnchantmentType.WEAPON, new EntityEquipmentSlot[] {EntityEquipmentSlot.MAINHAND}) {
            @Override
            public String getTranslatedName(int level) {
                return "Frost " + level;
            }
        };
        own.setName("as.ownName");
        own.setRegistryName(new ResourceLocation("enchidstest", "enchantment.as.ownName"));
        Registries1122.ENCHANTMENTS.register(own);
        var name = Enchantments1122.ownName(holder(id(own)), 2);
        assertEquals("Frost 2", name.getString());
        assertEquals(net.minecraft.network.chat.TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.GRAY), name.getStyle().getColor());
        assertNull(Enchantments1122.ownName(holder(id(ench("as_plain", "as.plain"))), 1), "a name of the language file stays the game's");
        assertNull(Enchantments1122.ownName(holder("minecraft:sharpness"), 1));
        assertNull(Enchantments1122.ownName(holder("othermod:venom"), 1));
    }
}
