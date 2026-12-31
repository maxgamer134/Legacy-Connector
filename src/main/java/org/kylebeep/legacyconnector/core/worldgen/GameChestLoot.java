package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.CompositeEntryBase;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction;
import net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction;

/**
 * Carries what mods did to the game's own entries of an old chest list ({@link OldChestList}) into the modern table of the chest: the item's entries there
 * weigh as much more or less as the old one did, none when it was taken out. The draws stay, so the other items of the pool come in its place, as they did.
 */
public final class GameChestLoot {
    /** Shares of a weight are kept to this part. */
    private static final int FINE = 1000;

    private GameChestLoot() {}

    /**
     * @param enchanted whether it is the enchanted book, which modern tables make of a book
     * @param share     the part of its weight that stays
     * @param back      what stands beside it now: the part of the old weight, and the entry of a given weight
     */
    public record Change(Item item, boolean enchanted, double share, List<Back> back) {
        private boolean of(LootItem entry) {
            Item there = entry.item.value();
            if (there == Items.ENCHANTED_BOOK) return enchanted;
            if (there != (enchanted ? Items.BOOK : item)) return false;
            return there != Items.BOOK || enchanted == entry.functions.stream().anyMatch(f -> f instanceof EnchantRandomlyFunction || f instanceof EnchantWithLevelsFunction);
        }
    }

    public record Back(double share, IntFunction<LootPoolEntryContainer.Builder<?>> entry) {}

    /** @return the changes the table has no entry for */
    public static Set<Change> apply(LootTable table, List<Change> changes) {
        Set<Change> left = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        left.addAll(changes);
        for (LootPool pool : table.pools) {
            if (pool.getName() != null && pool.getName().startsWith("legacyconnector:")) continue; // what old mods added
            List<LootPoolSingletonContainer> all = new ArrayList<>();
            for (LootPoolEntryContainer e : pool.entries) singles(e, all);
            Map<LootPoolSingletonContainer, Double> weights = new IdentityHashMap<>();
            record New(Back back, double weight) {}
            List<New> added = new ArrayList<>();
            for (Change change : changes) {
                double there = 0;
                boolean found = false;
                for (var e : all) {
                    if (!(e instanceof LootItem item) || !change.of(item)) continue;
                    found = true;
                    there += e.weight;
                    weights.put(e, e.weight * change.share());
                }
                if (!found) continue;
                left.remove(change);
                for (Back b : change.back()) added.add(new New(b, there * b.share()));
            }
            if (weights.isEmpty()) continue;
            boolean whole = weights.values().stream().allMatch(GameChestLoot::isWhole) && added.stream().allMatch(n -> isWhole(n.weight()));
            double sum = all.stream().mapToDouble(e -> weights.getOrDefault(e, (double) e.weight)).sum() + added.stream().mapToDouble(New::weight).sum();
            int by = whole || sum * FINE > Integer.MAX_VALUE / 4 ? 1 : FINE;
            for (var e : all) e.weight = weight(weights.getOrDefault(e, (double) e.weight) * by);
            if (added.isEmpty()) continue;
            List<LootPoolEntryContainer> entries = new ArrayList<>(pool.entries);
            for (New n : added) entries.add(n.back().entry().apply(weight(n.weight() * by)).build());
            pool.entries = List.copyOf(entries);
        }
        return left;
    }

    private static boolean isWhole(double weight) {
        return Math.abs(weight - Math.rint(weight)) < 1.0E-6;
    }

    private static int weight(double weight) {
        return weight <= 0 ? 0 : (int) Math.max(1, Math.round(weight));
    }

    private static void singles(LootPoolEntryContainer entry, List<LootPoolSingletonContainer> into) {
        if (entry instanceof LootPoolSingletonContainer s) into.add(s);
        else if (entry instanceof CompositeEntryBase c) for (LootPoolEntryContainer child : c.children) singles(child, into);
    }
}
