package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType;
import legacyconnector.v1_12_2.net.minecraft.item.EnumRarity;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeDictionary;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.crossversion.CrossVersion;

/**
 * Forge's enum extension never looked at the names already there: a mod that calls every tool material "" gets one constant per call, each with its own
 * repair item. All helpers of both shims, the in-place versions' {@code create} (which did look), and what reads the enums afterwards.
 */
class RepeatedEnumNamesTest {
    enum Extensible { A, B }

    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    /** Two calls with one name: two constants at the end of values(), each at its own ordinal; the last one answers valueOf. */
    private static <T> void twice(String what, Supplier<T> add, Supplier<T[]> values, Function<T, Integer> ordinal, Supplier<T> valueOf) {
        int before = values.get().length;
        T first = add.get(), second = add.get();
        assertNotNull(first, what);
        assertNotSame(first, second, what);
        T[] all = values.get();
        assertEquals(before + 2, all.length, what);
        assertSame(first, all[ordinal.apply(first)], what);
        assertSame(second, all[ordinal.apply(second)], what);
        assertEquals(before + 1, ordinal.apply(second), what);
        assertSame(second, valueOf.get(), what);
    }

    private static <T extends Enum<T>> void twice(Class<T> type, String name, Supplier<T> add) {
        twice(type.getName(), add, type::getEnumConstants, Enum::ordinal, () -> Enum.valueOf(type, name));
    }

    @Test
    void everyMaterialNamedNothingHasItsOwnRepairItem() {
        var a = legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addToolMaterial("", 3, 100, 5F, 1F, 10);
        a.setRepairItem(new ItemStack(Items.iron_ingot));
        var b = legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.<Item.ToolMaterial>addEnum(Item.ToolMaterial.class, "",
                new Class<?>[] {int.class, int.class, float.class, float.class, int.class}, new Object[] {4, 200, 6F, 2F, 12});
        b.setRepairItem(new ItemStack(Items.diamond));
        assertEquals(100, a.getMaxUses());
        assertEquals(200, b.getMaxUses());
        assertSame(Items.iron_ingot, a.getBaseItemForRepair());
        assertSame(Items.diamond, b.getBaseItemForRepair());

        EnumMap<Item.ToolMaterial, String> map = new EnumMap<>(Item.ToolMaterial.class);
        map.put(a, "a");
        map.put(b, "b");
        assertEquals("a", map.get(a));
        assertEquals("b", map.get(b));
        assertTrue(EnumSet.allOf(Item.ToolMaterial.class).containsAll(List.of(a, b)));
    }

    @Test
    void every1710Helper() {
        final String n = "";
        int[] four = {1, 2, 3, 4};
        twice(Item.ToolMaterial.class, n, () -> legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addToolMaterial(n, 1, 2, 3F, 4F, 5));
        twice(ItemArmor.ArmorMaterial.class, n, () -> legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addArmorMaterial(n, 5, four, 5));
        twice(legacyconnector.v1_7_10.net.minecraft.item.EnumAction.class, n, () -> legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addAction(n));
        twice(legacyconnector.v1_7_10.net.minecraft.item.EnumRarity.class, n, () -> legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addRarity(n,
                legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.RED, "x"));
        twice(legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureAttribute.class, n,
                () -> legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addCreatureAttribute(n));
        twice(legacyconnector.v1_7_10.net.minecraft.enchantment.EnumEnchantmentType.class, n,
                () -> legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addEnchantmentType(n));
        twice(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.class, n, () -> legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addSkyBlock(n, 3));
        twice(legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType.class, n,
                () -> legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addEnum(legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType.class, n));
    }

    @Test
    void every1122Helper() {
        final String n = "LCTEST_TWICE";
        int[] four = {1, 2, 3, 4};
        twice("tool", () -> legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper.addToolMaterial(n, 1, 2, 3F, 4F, 5),
                legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial::values, t -> t.ordinal(),
                () -> legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial.valueOf(n));
        twice("armor", () -> legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper.addArmorMaterial(n, "t", 5, four, 5, null, 0F),
                legacyconnector.v1_12_2.net.minecraft.item.ItemArmor.ArmorMaterial::values, t -> t.ordinal(),
                () -> legacyconnector.v1_12_2.net.minecraft.item.ItemArmor.ArmorMaterial.valueOf(n));
        twice("rarity", () -> legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper.addRarity(n,
                legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting.RED, "x"), EnumRarity::values, EnumRarity::ordinal, () -> EnumRarity.valueOf(n));
        twice("enchantment type", () -> legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper.addEnchantmentType(n, i -> true),
                EnumEnchantmentType::values, EnumEnchantmentType::ordinal, () -> EnumEnchantmentType.valueOf(n));
        // the generic factory
        Class<?>[] types = {legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting.class, String.class};
        Object[] args = {legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting.BLUE, "y"};
        twice("generic rarity", () -> legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper.addEnum(EnumRarity.class, n, types, args), EnumRarity::values, EnumRarity::ordinal,
                () -> EnumRarity.valueOf(n));
        twice(legacyconnector.v1_12_2.net.minecraft.item.EnumAction.class, n, () -> legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper.addAction(n));
        twice(legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.class, n,
                () -> legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper.addCreatureAttribute(n));
        // a plant type is asked for by name: there Forge looked first
        assertSame(legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType.getPlantType("LCTEST_Plant"),
                legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType.getPlantType("lctest_plant"));
    }

    /** Java builds a static final field into the code it compiles, so the array behind values() may not be one. */
    @Test
    void theArrayOfAnExtendableEnumIsNotFinal() throws Exception {
        for (Class<?> type : new Class<?>[] {Item.ToolMaterial.class, ItemArmor.ArmorMaterial.class, legacyconnector.v1_7_10.net.minecraft.item.EnumAction.class,
                EnumEnchantmentType.class, EnumRarity.class, legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial.class,
                org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantmentCategory.class}) {
            assertFalse(java.lang.reflect.Modifier.isFinal(type.getDeclaredField("$VALUES").getModifiers()), type.getName());
        }
    }

    /** A values() in much use kept answering the array from before; Class keeps copies of its own for valueOf, EnumMap and EnumSet. */
    @Test
    void anEnumInMuchUseShowsWhatIsAdded() throws Exception {
        String name = "LCTEST_HOT";
        assertThrows(IllegalArgumentException.class, () -> EnumEnchantmentType.valueOf(name));
        assertFalse(EnumSet.allOf(EnumEnchantmentType.class).isEmpty());
        long seen = 0;
        for (int round = 0; round < 20; round++) { // the compiler works beside the test: many calls, and time for it between them
            for (int i = 0; i < 50_000; i++) seen += EnumEnchantmentType.values().length;
            Thread.sleep(50);
        }
        assertTrue(seen > 0);
        int before = EnumEnchantmentType.values().length;
        var added = legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper.addEnchantmentType(name, i -> true);
        assertEquals(before + 1, EnumEnchantmentType.values().length);
        assertSame(added, EnumEnchantmentType.values()[before]);
        assertSame(added, EnumEnchantmentType.valueOf(name));
        assertTrue(EnumSet.allOf(EnumEnchantmentType.class).contains(added));
        EnumMap<EnumEnchantmentType, String> map = new EnumMap<>(EnumEnchantmentType.class);
        map.put(added, "added");
        assertEquals("added", map.get(added));
    }

    @Test
    void theInPlaceVersionsCreate() {
        // the extender of these versions writes a loop over values() into create: a name that is there, in any case, answers its constant
        assertSame(Extensible.A, legacyconnector.v1_20_1.ExtensibleEnums1201.create(Extensible.class, "a", new Class[0], new Object[0]));
        var c = legacyconnector.v1_20_1.ExtensibleEnums1201.create(Extensible.class, "C", new Class[0], new Object[0]);
        assertSame(c, legacyconnector.v1_20_1.ExtensibleEnums1201.create(Extensible.class, "c", new Class[0], new Object[0]));
        assertEquals(3, Extensible.values().length);
        assertSame(c, Extensible.values()[2]);
        var category = org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantmentCategory.create("LCTEST_CAT", i -> true);
        assertSame(category, org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantmentCategory.create("lctest_cat", i -> false));
    }

    @Test
    void anAddedConstantIsSoundWhereTheLayerSwitches() {
        // the switch maps are made now, before the constants
        assertEquals(net.minecraft.world.item.UseAnim.BOW, legacyconnector.v1_7_10.net.minecraft.item.EnumAction.bow.mcc$modern());
        assertEquals(net.minecraft.world.item.UseAnim.BOW, legacyconnector.v1_12_2.net.minecraft.item.EnumAction.BOW.mcc$modern());
        assertEquals(net.minecraft.world.item.Rarity.EPIC, legacyconnector.v1_7_10.net.minecraft.item.EnumRarity.epic.mcc$modern());
        assertEquals(net.minecraft.world.item.UseAnim.NONE, legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addAction("bow").mcc$modern());
        assertEquals(net.minecraft.world.item.UseAnim.NONE, legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper.addAction("BOW").mcc$modern());
        assertEquals(net.minecraft.world.item.Rarity.RARE, legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addRarity("epic",
                legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.BLUE, "x").mcc$modern());
    }

    @Test
    void biomeTypesAreMadeOnRequestOnceAndReadBackFromABiome() {
        var plains = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains;
        assertTrue(BiomeDictionary.isBiomeOfType(plains, BiomeDictionary.Type.PLAINS));
        assertFalse(BiomeDictionary.isBiomeOfType(plains, BiomeDictionary.Type.DESERT));
        var made = BiomeDictionary.Type.getType("lctest_haunted");
        assertEquals("LCTEST_HAUNTED", made.name());
        assertSame(made, BiomeDictionary.Type.getType("LCTEST_Haunted"));
        assertFalse(BiomeDictionary.isBiomeOfType(plains, made));
        assertTrue(BiomeDictionary.registerBiomeType(plains, made));
        assertTrue(BiomeDictionary.isBiomeOfType(plains, made));
        assertTrue(List.of(BiomeDictionary.getTypesForBiome(plains)).contains(made));
        assertTrue(BiomeDictionary.isBiomeOfType(plains, BiomeDictionary.Type.getType("lctest_open", BiomeDictionary.Type.PLAINS)));
    }

    @Test
    void theOtherVersionKeepsSameNamedMaterialsApart() {
        for (String name : new String[] {"", "LCTEST_STEEL"}) {
            var a = legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addToolMaterial(name, 1, 111, 5F, 1F, 10);
            var b = legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addToolMaterial(name, 2, 222, 6F, 2F, 12);
            var type = legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial.class;
            var a2 = type.cast(CrossVersion.convert(a, type));
            var b2 = type.cast(CrossVersion.convert(b, type));
            assertEquals(111, a2.getMaxUses());
            assertEquals(222, b2.getMaxUses());
            assertSame(a, CrossVersion.convert(a2, Item.ToolMaterial.class));
            assertSame(b, CrossVersion.convert(b2, Item.ToolMaterial.class));
        }
    }
}
