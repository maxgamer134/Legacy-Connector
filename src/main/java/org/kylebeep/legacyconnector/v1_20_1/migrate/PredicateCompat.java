package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.advancements.critereon.EnchantmentPredicate;
import net.minecraft.advancements.critereon.ItemCustomDataPredicate;
import net.minecraft.advancements.critereon.ItemDamagePredicate;
import net.minecraft.advancements.critereon.ItemEnchantmentsPredicate;
import net.minecraft.advancements.critereon.ItemPotionsPredicate;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.advancements.critereon.ItemSubPredicate;
import net.minecraft.advancements.critereon.ItemSubPredicates;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.advancements.critereon.NbtPredicate;
import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.alchemy.Potion;

/**
 * 1.20.1 built an {@code ItemPredicate} from its parts with a constructor ({@code new ItemPredicate(tag, items, count, durability, enchantments,
 * storedEnchantments, potion, nbt)}); in 1.21.1 it is a record of an item set, a count, component predicates and sub-predicates. The same parts, in the new shape.
 * Also the {@code ANY} / {@code NONE} constants the predicate classes had.
 */
public final class PredicateCompat {
    private PredicateCompat() {}

    /** {@code new ItemPredicate(tag, items, count, durability, enchantments, storedEnchantments, potion, nbt)}; a null or ANY part matches everything. */
    public static ItemPredicate newItemPredicate(TagKey<Item> tag, Set<Item> items, MinMaxBounds.Ints count, MinMaxBounds.Ints durability, EnchantmentPredicate[] enchantments,
            EnchantmentPredicate[] storedEnchantments, Potion potion, NbtPredicate nbt) {
        Optional<HolderSet<Item>> set = Optional.empty();
        if (tag != null) {
            set = Optional.of(BuiltInRegistries.ITEM.getOrCreateTag(tag));
        } else if (items != null && !items.isEmpty()) {
            set = Optional.of(HolderSet.direct(Item::builtInRegistryHolder, new ArrayList<>(items)));
        }
        Map<ItemSubPredicate.Type<?>, ItemSubPredicate> subs = new LinkedHashMap<>();
        if (durability != null && !durability.isAny()) subs.put(ItemSubPredicates.DAMAGE, ItemDamagePredicate.durability(durability));
        List<EnchantmentPredicate> on = asking(enchantments), stored = asking(storedEnchantments);
        if (!on.isEmpty()) subs.put(ItemSubPredicates.ENCHANTMENTS, ItemEnchantmentsPredicate.enchantments(on));
        if (!stored.isEmpty()) subs.put(ItemSubPredicates.STORED_ENCHANTMENTS, ItemEnchantmentsPredicate.storedEnchantments(stored));
        if (potion != null) subs.put(ItemSubPredicates.POTIONS, ItemPotionsPredicate.potions(HolderSet.direct(BuiltInRegistries.POTION.wrapAsHolder(potion))));
        if (nbt != null && !nbt.tag().isEmpty()) subs.put(ItemSubPredicates.CUSTOM_DATA, ItemCustomDataPredicate.customData(nbt));
        return new ItemPredicate(set, count == null ? MinMaxBounds.Ints.ANY : count, DataComponentPredicate.EMPTY, subs);
    }

    /** The two predicates known by identity, built on first use: this class is loaded before the game's registries are ready. */
    private static final class Any {
        static final EnchantmentPredicate ENCHANTMENT = new EnchantmentPredicate(Optional.empty(), MinMaxBounds.Ints.ANY);
        static final NbtPredicate NBT = new NbtPredicate(new CompoundTag());
    }

    /** {@code EnchantmentPredicate.ANY}: asks for nothing, where 1.21.1's with the same parts asks for an enchantment of any kind. */
    public static EnchantmentPredicate enchantmentAny() {
        return Any.ENCHANTMENT;
    }

    /** The predicates that ask for something. */
    private static List<EnchantmentPredicate> asking(EnchantmentPredicate[] all) {
        return all == null ? List.of() : java.util.Arrays.stream(all).filter(p -> p != null && p != Any.ENCHANTMENT).toList();
    }

    // ---- the old fields, read back from the record (access rows of mc-calls.tsv; Mekanism reads them by name to rebuild loot predicates) ----------

    /** 1.20.1's {@code ItemPredicate.tag}: the item tag the predicate's set is, or null for a set of items or none. */
    public static TagKey<Item> itemPredicateTag(ItemPredicate predicate) {
        return predicate.items().flatMap(set -> set instanceof HolderSet.Named<Item> named ? Optional.of(named.key()) : Optional.empty()).orElse(null);
    }

    /** 1.20.1's {@code ItemPredicate.items}: the items of a set that is not a tag, or null (no set, or a tag). */
    public static Set<Item> itemPredicateItems(ItemPredicate predicate) {
        Optional<HolderSet<Item>> set = predicate.items();
        if (set.isEmpty() || set.get() instanceof HolderSet.Named<Item>) return null;
        Set<Item> out = new java.util.LinkedHashSet<>();
        for (var holder : set.get()) out.add(holder.value());
        return out;
    }

    /** {@code ItemPredicate.durability}: the bounds of its damage sub-predicate, or ANY. */
    public static MinMaxBounds.Ints itemPredicateDurability(ItemPredicate predicate) {
        return predicate.subPredicates().get(ItemSubPredicates.DAMAGE) instanceof ItemDamagePredicate damage ? damage.durability() : MinMaxBounds.Ints.ANY;
    }

    /** {@code ItemPredicate.enchantments}: the enchantment predicates of its enchantments sub-predicate, or none ({@code EnchantmentPredicate.NONE}). */
    public static EnchantmentPredicate[] itemPredicateEnchantments(ItemPredicate predicate) {
        return enchantmentsOf(predicate.subPredicates().get(ItemSubPredicates.ENCHANTMENTS));
    }

    /** {@code ItemPredicate.storedEnchantments}: those of its stored enchantments sub-predicate (an enchanted book's), or none. */
    public static EnchantmentPredicate[] itemPredicateStoredEnchantments(ItemPredicate predicate) {
        return enchantmentsOf(predicate.subPredicates().get(ItemSubPredicates.STORED_ENCHANTMENTS));
    }

    private static EnchantmentPredicate[] enchantmentsOf(ItemSubPredicate sub) {
        return sub instanceof ItemEnchantmentsPredicate e ? e.enchantments().toArray(new EnchantmentPredicate[0]) : enchantmentNone();
    }

    /** {@code ItemPredicate.potion}: the one potion its potions sub-predicate names, or null (none, or several: the old field held one). */
    public static Potion itemPredicatePotion(ItemPredicate predicate) {
        if (!(predicate.subPredicates().get(ItemSubPredicates.POTIONS) instanceof ItemPotionsPredicate potions) || potions.potions().size() != 1) return null;
        return potions.potions().get(0).value();
    }

    /** {@code ItemPredicate.nbt}: the NBT predicate of its custom data sub-predicate, or ANY. */
    public static NbtPredicate itemPredicateNbt(ItemPredicate predicate) {
        return predicate.subPredicates().get(ItemSubPredicates.CUSTOM_DATA) instanceof ItemCustomDataPredicate data ? data.value() : nbtAny();
    }

    /** {@code NbtPredicate.ANY}: matches every tag. */
    public static NbtPredicate nbtAny() {
        return Any.NBT;
    }

    /** {@code NbtPredicate.matches(Tag)}: ANY matches whatever it is, also no tag at all (a stack without one). */
    public static boolean nbtMatches(NbtPredicate predicate, net.minecraft.nbt.Tag tag) {
        return predicate == Any.NBT || predicate.matches(tag);
    }

    /** {@code StatePropertiesPredicate.ANY}: no property constraints. */
    public static StatePropertiesPredicate stateAny() {
        return new StatePropertiesPredicate(List.of());
    }

    /** {@code EnchantmentPredicate.NONE}: the empty list of enchantment predicates. */
    public static EnchantmentPredicate[] enchantmentNone() {
        return new EnchantmentPredicate[0];
    }

    /** Helps arrays of predicates come out as lists. */
    static List<EnchantmentPredicate> list(EnchantmentPredicate[] a) {
        return a == null ? List.of() : Arrays.asList(a);
    }
}
