package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/**
 * The game's enchantments on the items of old mods. Up to 1.20.1 an enchantment had a category and the category asked the item's class ({@code ArmorItem}
 * with its slot, {@code SwordItem}, {@code DiggerItem}, {@code BowItem}, anything that wears out). 1.21.1 reads item tags, {@code #minecraft:enchantable/*},
 * which no old mod could fill: 1.20.1 had tags for swords and tools only, and mods did not have to use them. Armour, bows, crossbows, rods, tridents and
 * every other item that wears out took no enchantment of the game's, in the anvil or at the enchanting table.
 *
 * <p>The items go into the tags by the category that took them ({@link LegacyEnchantmentCategory}, with what mixins added to it). They are written to the
 * lowest data pack: a tag file of a mod or of the world lies above it and may take an item out again, and what it holds already stays one entry.
 */
public final class EnchantableItems1201 {
    private EnchantableItems1201() {}

    /** {@code GeneratedPack.Contributor}, of the bottom pack. */
    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        Set<String> mods = Forge1201Runtime.contentModIds();
        tags(BuiltInRegistries.ITEM, item -> {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            // by the name first: a mod's sword is often the game's own SwordItem class; by the class for one registered under another name
            return mods.contains(id.getNamespace()) || LegacyCallers.fromTranslatedJar(item.getClass());
        }, item -> BuiltInRegistries.ITEM.getKey(item).toString()).forEach((tag, items) -> {
            byte[] file = file(items).toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/minecraft/tags/item/enchantable/" + tag + ".json", () -> file);   // the pack's map joins a tag that is written more than once
        });
    }

    /** Tag name below {@code enchantable/} to the names of the old mods' items that go into it. */
    static Map<String, Set<String>> tags(Iterable<Item> all, Predicate<Item> old, java.util.function.Function<Item, String> name) {
        Map<String, Set<String>> tags = new TreeMap<>();
        for (Item item : all) {
            if (!old.test(item)) continue;
            for (String tag : of(item)) tags.computeIfAbsent(tag, t -> new TreeSet<>()).add(name.apply(item));
        }
        return tags;
    }

    /**
     * The tags of one item. 1.21.1's enchantments name them like this: {@code sword} knockback, looting, sweeping edge and, at the table, sharpness, smite and
     * bane of arthropods; {@code sharp_weapon} (held by {@code weapon}) the same three in the anvil, which took axes as well; {@code mining} efficiency;
     * {@code mining_loot} silk touch and fortune; the four armour slots (held by {@code armor}) protection and the slot's own; {@code durability} (held by
     * {@code vanishing}) unbreaking and mending; {@code equippable} the curse of binding.
     */
    static Set<String> of(Item item) {
        Set<String> tags = new TreeSet<>();
        if (LegacyEnchantmentCategory.WEAPON.canEnchant(item)) {
            tags.add("sword");
            tags.add("sharp_weapon");
        }
        if (item instanceof AxeItem) tags.add("sharp_weapon");   // DamageEnchantment.canEnchant
        if (LegacyEnchantmentCategory.DIGGER.canEnchant(item)) {
            tags.add("mining");
            tags.add("mining_loot");
        }
        if (LegacyEnchantmentCategory.ARMOR_FEET.canEnchant(item)) tags.add("foot_armor");
        if (LegacyEnchantmentCategory.ARMOR_LEGS.canEnchant(item)) tags.add("leg_armor");
        if (LegacyEnchantmentCategory.ARMOR_CHEST.canEnchant(item)) tags.add("chest_armor");
        if (LegacyEnchantmentCategory.ARMOR_HEAD.canEnchant(item)) tags.add("head_armor");
        if (LegacyEnchantmentCategory.ARMOR.canEnchant(item)) tags.add("armor");
        if (LegacyEnchantmentCategory.BOW.canEnchant(item)) tags.add("bow");
        if (LegacyEnchantmentCategory.CROSSBOW.canEnchant(item)) tags.add("crossbow");
        if (LegacyEnchantmentCategory.TRIDENT.canEnchant(item)) tags.add("trident");
        if (LegacyEnchantmentCategory.FISHING_ROD.canEnchant(item)) tags.add("fishing");
        if (LegacyEnchantmentCategory.BREAKABLE.canEnchant(item)) tags.add("durability");
        if (LegacyEnchantmentCategory.WEARABLE.canEnchant(item)) tags.add("equippable");
        if (LegacyEnchantmentCategory.VANISHABLE.canEnchant(item)) tags.add("vanishing");
        return tags;
    }

    private static JsonObject file(Collection<String> items) {
        JsonArray values = new JsonArray();
        for (String item : items) values.add(item);
        JsonObject tag = new JsonObject();
        tag.add("values", values);
        return tag;
    }
}
