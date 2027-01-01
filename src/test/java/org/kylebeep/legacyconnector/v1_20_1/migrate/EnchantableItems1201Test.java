package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.enchantment.Enchantment;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The tags the game's enchantments read, by what 1.20.1's categories asked of an item, and an item's own answer in the anvil. */
class EnchantableItems1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** An axe, a sword and a helmet that take nothing but fire aspect at the enchanting table. */
    static class Choosy extends AxeItem {
        Choosy() { super(Tiers.IRON, new Item.Properties().durability(9)); }

        @Override public boolean isPrimaryItemFor(ItemStack stack, Holder<Enchantment> e) { return fire(e); }
    }

    static class ChoosyBlade extends SwordItem {
        ChoosyBlade() { super(Tiers.IRON, new Item.Properties()); }

        @Override public boolean isPrimaryItemFor(ItemStack stack, Holder<Enchantment> e) { return fire(e); }
    }

    static class SonOfChoosy extends ChoosyBlade {}

    static class ChoosyHelmet extends ArmorItem {
        ChoosyHelmet() { super(ArmorMaterials.IRON, Type.HELMET, new Item.Properties()); }

        @Override public boolean isPrimaryItemFor(ItemStack stack, Holder<Enchantment> e) { return fire(e); }
    }

    private static boolean fire(Holder<Enchantment> e) {
        return e.unwrapKey().orElseThrow().location().getPath().equals("fire_aspect");
    }

    /** An item outside registration: the item registry is open only for the constructor call, its holder is dropped with the map. */
    private static <T extends Item> T made(Supplier<T> item) throws Exception {
        Field frozen = MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        Field intrusive = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        intrusive.setAccessible(true);
        boolean wasFrozen = frozen.getBoolean(BuiltInRegistries.ITEM);
        Object before = intrusive.get(BuiltInRegistries.ITEM);
        frozen.setBoolean(BuiltInRegistries.ITEM, false);
        intrusive.set(BuiltInRegistries.ITEM, new IdentityHashMap<>());
        try {
            return item.get();
        } finally {
            intrusive.set(BuiltInRegistries.ITEM, before);
            frozen.setBoolean(BuiltInRegistries.ITEM, wasFrozen);
        }
    }

    @Test
    void armourGoesIntoItsSlot() {
        assertEquals(Set.of("armor", "head_armor", "durability", "equippable", "vanishing"), EnchantableItems1201.of(Items.IRON_HELMET));
        assertEquals(Set.of("armor", "chest_armor", "durability", "equippable", "vanishing"), EnchantableItems1201.of(Items.IRON_CHESTPLATE));
        assertEquals(Set.of("armor", "leg_armor", "durability", "equippable", "vanishing"), EnchantableItems1201.of(Items.IRON_LEGGINGS));
        assertEquals(Set.of("armor", "foot_armor", "durability", "equippable", "vanishing"), EnchantableItems1201.of(Items.IRON_BOOTS));
    }

    @Test
    void weaponsAndTools() {
        assertEquals(Set.of("sword", "sharp_weapon", "durability", "vanishing"), EnchantableItems1201.of(Items.IRON_SWORD));
        assertEquals(Set.of("sharp_weapon", "mining", "mining_loot", "durability", "vanishing"), EnchantableItems1201.of(Items.IRON_AXE));
        assertEquals(Set.of("mining", "mining_loot", "durability", "vanishing"), EnchantableItems1201.of(Items.IRON_PICKAXE));
        assertEquals(Set.of("bow", "durability", "vanishing"), EnchantableItems1201.of(Items.BOW));
        assertEquals(Set.of("crossbow", "durability", "vanishing"), EnchantableItems1201.of(Items.CROSSBOW));
        assertEquals(Set.of("trident", "durability", "vanishing"), EnchantableItems1201.of(Items.TRIDENT));
        assertEquals(Set.of("fishing", "durability", "vanishing"), EnchantableItems1201.of(Items.FISHING_ROD));
        assertEquals(Set.of("durability", "vanishing"), EnchantableItems1201.of(Items.FLINT_AND_STEEL));
    }

    @Test
    void whatTookNothingTakesNothing() {
        assertEquals(Set.of(), EnchantableItems1201.of(Items.STICK));
        assertEquals(Set.of(), EnchantableItems1201.of(Items.BOOK));
    }

    @Test
    void onlyOldModsItemsAreWritten() {
        Map<String, Set<String>> tags = EnchantableItems1201.tags(List.of(Items.IRON_HELMET, Items.IRON_SWORD, Items.STICK, Items.BOW),
                i -> i != Items.IRON_SWORD, i -> BuiltInRegistries.ITEM.getKey(i).getPath());
        assertEquals(Set.of("iron_helmet"), tags.get("head_armor"));
        assertEquals(Set.of("iron_helmet", "bow"), tags.get("durability"));
        assertFalse(tags.containsKey("sword"));
    }

    private static boolean anvil(Item item, String enchantment, boolean byTag) {
        Holder<Enchantment> e = LegacyEnchantment.builtInEnchantments()
                .getOrThrow(ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.withDefaultNamespace(enchantment)));
        return LegacyEnchantmentViews.itemSays(new ItemStack(item), e, byTag);
    }

    @Test
    void theItemsOwnAnswerCountsInTheAnvil() throws Exception {
        Item blade = made(ChoosyBlade::new);
        assertFalse(anvil(blade, "sharpness", true));   // its tag says yes, the item no
        assertTrue(anvil(blade, "fire_aspect", false)); // its tag says no, the item yes
        assertTrue(anvil(blade, "unbreaking", false));  // everything that wears out, without asking
    }

    @Test
    void someKindsDoNotAsk() throws Exception {
        Item axe = made(Choosy::new);
        for (String damage : new String[] {"sharpness", "smite", "bane_of_arthropods"}) assertTrue(anvil(axe, damage, false), damage);
        assertFalse(anvil(axe, "efficiency", true));
        Item helmet = made(ChoosyHelmet::new);
        assertTrue(anvil(helmet, "thorns", false));
        assertFalse(anvil(helmet, "protection", true));
    }

    @Test
    void onlyAnOldModsOwnMethodIsAnAnswer() {
        assertTrue(LegacyEnchantmentViews.answers(ChoosyBlade.class, c -> c.getSimpleName().contains("Choosy")));
        assertTrue(LegacyEnchantmentViews.answers(SonOfChoosy.class, c -> c.getSimpleName().contains("Choosy")));
        assertFalse(LegacyEnchantmentViews.answers(ChoosyBlade.class, c -> false));
        assertFalse(LegacyEnchantmentViews.answers(SwordItem.class, c -> true));
    }
}
