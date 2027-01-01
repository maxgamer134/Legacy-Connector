package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker;
import legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType;
import legacyconnector.v1_12_2.net.minecraft.item.EnumRarity;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting;
import legacyconnector.v1_12_2.net.minecraft.world.DimensionType;
import legacyconnector.v1_12_2.net.minecraftforge.client.EnumHelperClient;
import legacyconnector.v1_12_2.net.minecraftforge.common.BiomeDictionary;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantmentCategory;

/**
 * What was an enum in the mod's version is one here: {@code EnumSet.noneOf} of a class throws "not an enum" (a mod that collected enchantment categories
 * crashed the anvil and left the enchanting table without offers). {@code tools/dev/check_former_enums.py} finds the classes; this holds the added constants to it.
 */
class FormerEnumsTest {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    /** Everything Java does with an enum, with a constant that was there and one added now. */
    private static <T extends Enum<T>> void actsAsEnum(Class<T> type, T there, Supplier<T> add) {
        EnumSet<T> before = EnumSet.allOf(type);
        T added = add.get();
        assertSame(type, added.getDeclaringClass());
        assertTrue(there.compareTo(added) < 0);
        assertSame(added, type.getEnumConstants()[added.ordinal()]);
        assertSame(added, Enum.valueOf(type, added.name()));
        assertEquals(before.size() + 1, EnumSet.allOf(type).size());
        EnumSet<T> set = EnumSet.noneOf(type);
        set.add(there);
        set.add(added);
        assertEquals(EnumSet.of(there, added), set);
        EnumMap<T, String> map = new EnumMap<>(type);
        map.put(added, "added");
        map.put(there, "there");
        assertEquals("added", map.get(added));
        assertEquals("there", map.get(there));
    }

    @Test
    void enchantmentCategories() {
        actsAsEnum(LegacyEnchantmentCategory.class, LegacyEnchantmentCategory.ARMOR, () -> LegacyEnchantmentCategory.create("LCTEST_FORMER", i -> true));
        assertTrue(LegacyEnchantmentCategory.valueOf("LCTEST_FORMER").canEnchant(net.minecraft.world.item.Items.STICK));
        assertEquals("ARMOR ARMOR_FEET ARMOR_LEGS ARMOR_CHEST ARMOR_HEAD WEAPON DIGGER FISHING_ROD TRIDENT BREAKABLE BOW WEARABLE CROSSBOW VANISHABLE",
                java.util.Arrays.stream(LegacyEnchantmentCategory.values()).limit(14).map(Enum::name).collect(java.util.stream.Collectors.joining(" ")));
    }

    @Test
    void theTiersOf1122() {
        actsAsEnum(Item.ToolMaterial.class, Item.ToolMaterial.DIAMOND, () -> EnumHelper.addToolMaterial("LCTEST_FORMER", 1, 2, 3F, 4F, 5));
        actsAsEnum(ItemArmor.ArmorMaterial.class, ItemArmor.ArmorMaterial.CHAIN,
                () -> EnumHelper.addArmorMaterial("LCTEST_FORMER", "lctest:former", 5, new int[] {1, 2, 3, 4}, 5, null, 0F));
        assertEquals("lctest:former", ItemArmor.ArmorMaterial.valueOf("LCTEST_FORMER").getName());
        assertEquals("chainmail", ItemArmor.ArmorMaterial.CHAIN.getName());
        actsAsEnum(EnumRarity.class, EnumRarity.RARE, () -> EnumHelper.addRarity("LCTEST_FORMER", TextFormatting.RED, "x"));
        actsAsEnum(EnumEnchantmentType.class, EnumEnchantmentType.ALL, () -> EnumHelper.addEnchantmentType("LCTEST_FORMER", i -> true));
        actsAsEnum(MusicTicker.MusicType.class, MusicTicker.MusicType.GAME, () -> EnumHelperClient.addMusicType("LCTEST_FORMER", null, 1, 2));
        actsAsEnum(DimensionType.class, DimensionType.OVERWORLD, () -> DimensionType.register("lctest former", "_former", 4711, null, true));
        assertSame(DimensionType.valueOf("lctest_former"), DimensionType.getById(4711));
        assertTrue(DimensionType.getById(4711).shouldLoadSpawn());
        actsAsEnum(BiomeDictionary.Type.class, BiomeDictionary.Type.HOT, () -> BiomeDictionary.Type.getType("lctest_former", BiomeDictionary.Type.PLAINS));
        assertTrue(BiomeDictionary.Type.getAll().contains(BiomeDictionary.Type.getType("LCTEST_Former")));
    }
}
