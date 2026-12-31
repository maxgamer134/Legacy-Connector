package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.item.ItemEnchantedBook;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureChestFields;
import legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.SetComponentsFunction;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import org.kylebeep.legacyconnector.core.worldgen.OldChestDraws;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.7.10 mods added their items to vanilla chests through {@code ChestGenHooks.addItem(category, entry)}. The vanilla chest loot
 * tables are data now, so each category becomes an extra pool on the matching table, with the draws and the odds of the old list
 * ({@link OldChestDraws}).
 */
public final class ChestLootBridge1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ChestLoot");

    /** 1.7.10 category -> loot table of the same structure. */
    private static final Map<String, String> TABLES = Map.ofEntries(
            Map.entry(ChestGenHooks.DUNGEON_CHEST, "minecraft:chests/simple_dungeon"),
            Map.entry(ChestGenHooks.MINESHAFT_CORRIDOR, "minecraft:chests/abandoned_mineshaft"),
            Map.entry(ChestGenHooks.PYRAMID_DESERT_CHEST, "minecraft:chests/desert_pyramid"),
            Map.entry(ChestGenHooks.PYRAMID_JUNGLE_CHEST, "minecraft:chests/jungle_temple"),
            Map.entry(ChestGenHooks.PYRAMID_JUNGLE_DISPENSER, "minecraft:chests/jungle_temple_dispenser"),
            Map.entry(ChestGenHooks.STRONGHOLD_CORRIDOR, "minecraft:chests/stronghold_corridor"),
            Map.entry(ChestGenHooks.STRONGHOLD_LIBRARY, "minecraft:chests/stronghold_library"),
            Map.entry(ChestGenHooks.STRONGHOLD_CROSSING, "minecraft:chests/stronghold_crossing"),
            Map.entry(ChestGenHooks.VILLAGE_BLACKSMITH, "minecraft:chests/village/village_weaponsmith"),
            Map.entry(ChestGenHooks.BONUS_CHEST, "minecraft:chests/spawn_bonus_chest"),
            Map.entry(StructureChestFields.NETHER_FORTRESS, "minecraft:chests/nether_bridge"));

    private ChestLootBridge1710() {}

    @SuppressWarnings("unchecked")
    private static <T> LootItemConditionalFunction.Builder<?> component(DataComponentType<T> type, Object value) {
        return SetComponentsFunction.setComponent(type, (T) value);
    }

    /** The modern loot table of a 1.7.10 chest category, or null (mod categories, the jungle dispenser is not a chest). */
    public static net.minecraft.resources.ResourceLocation tableFor(String category) {
        if (category == null || ChestGenHooks.PYRAMID_JUNGLE_DISPENSER.equals(category)) return null;
        String table = TABLES.get(category);
        return table == null ? null : net.minecraft.resources.ResourceLocation.parse(table);
    }

    public static void register(IEventBus gameBus) {
        gameBus.addListener((LootTableLoadEvent e) -> {
            for (var entry : TABLES.entrySet()) {
                if (!e.getName().toString().equals(entry.getValue())) continue;
                try {
                    write(entry.getKey(), e.getTable(), org.kylebeep.legacyconnector.v1_20_1.migrate.LootTableRegistries.of(e));
                } catch (RuntimeException | LinkageError ex) {
                    LOG.warn("Could not add the legacy loot of {} to {}: {}", entry.getKey(), entry.getValue(), ex.toString());
                }
            }
        });
    }

    /**
     * An enchanted book as 1.7.10's Item.getChestGenBase gave it, whatever the entry's own stack held: a book enchanted at level 30 in each
     * chest, with what the enchanting table has (its list left the treasure enchantments out, which 1.7.10 did not have).
     */
    private static LootPoolSingletonContainer.Builder<?> book(WeightedRandomChestContent c, int weight, HolderLookup.Provider registries) {
        int min = Math.max(1, c.theMinimumChanceToGenerateItem);
        return LootItem.lootTableItem(net.minecraft.world.item.Items.BOOK).setWeight(weight)
                .apply(new EnchantWithLevelsFunction.Builder(ConstantValue.exactly(30.0F)).fromOptions(
                        registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(EnchantmentTags.IN_ENCHANTING_TABLE)))
                .apply(SetItemCountFunction.setCount(UniformGenerator.between(min, Math.max(min, c.theMaximumChanceToGenerateItem))));
    }

    /** Any other entry with the stack it holds; null for one of nothing. */
    private static LootPoolSingletonContainer.Builder<?> stack(WeightedRandomChestContent c, int weight) {
        var stack = c.theItemId.mcc$asOne(); // a template of size 0 is one too: the entry says how many
        if (stack.isEmpty()) return null;
        int min = Math.max(1, c.theMinimumChanceToGenerateItem);
        int max = Math.max(min, c.theMaximumChanceToGenerateItem);
        var item = LootItem.lootTableItem(stack.getItem()).setWeight(weight).apply(SetItemCountFunction.setCount(UniformGenerator.between(min, max)));
        // the stack's data (NBT, damage) comes with it
        for (var component : stack.getComponentsPatch().entrySet()) {
            if (component.getValue().isPresent()) item.apply(component(component.getKey(), component.getValue().get()));
        }
        return item;
    }

    /** Puts what mods made of the category into the modern table: the game's own items as rare as they left them, and their own in pools beside. */
    public static void write(String category, net.minecraft.world.level.storage.loot.LootTable table, HolderLookup.Provider registries) {
        pools(category, registries, table).forEach(table::addPool);
    }

    /** The first of {@link #pools}, null without one: all there is when every entry was written for one version's list. */
    public static LootPool pool(String category, HolderLookup.Provider registries) {
        List<LootPool> pools = pools(category, registries);
        return pools.isEmpty() ? null : pools.get(0);
    }

    /** What mods added to the category: a pool for each list the weights were written for (the game's own changed between the versions). */
    public static List<LootPool> pools(String category, HolderLookup.Provider registries) {
        return pools(category, registries, null);
    }

    private static List<LootPool> pools(String category, HolderLookup.Provider registries, net.minecraft.world.level.storage.loot.LootTable table) {
        // Mods that appended to the structure piece's own chest array (reflection or direct access) instead of ChestGenHooks.
        WeightedRandomChestContent[] fields = StructureChestFields.extras(category);
        if (fields.length == 0 && ChestGenHooks.mcc$existing(category) == null) return List.of(); // no mod asked: none of the old items is loaded for it
        ChestGenHooks info = ChestGenHooks.getInfo(category);
        var changes = info.mcc$changes();
        List<WeightedRandomChestContent> mine = new ArrayList<>(changes.added());
        double rest = changes.rest();
        if (table != null && !changes.changed().isEmpty()) {
            // what the modern table does not have is the mod's own entry once it was put back
            var own = changes.changed().stream().filter(c -> c.game().theItemId != null).toList();
            var changed = own.stream().map(c -> new org.kylebeep.legacyconnector.core.worldgen.GameChestLoot.Change(c.game().theItemId.mcc$asOne().getItem(),
                    c.game().theItemId.getItem() instanceof ItemEnchantedBook, c.share(), c.back().stream().map(b ->
                    new org.kylebeep.legacyconnector.core.worldgen.GameChestLoot.Back(b.share(), w -> b.entry().theItemId.getItem() instanceof ItemEnchantedBook
                            ? book(b.entry(), w, registries) : stack(b.entry(), w))).toList())).toList();
            var left = org.kylebeep.legacyconnector.core.worldgen.GameChestLoot.apply(table, changed);
            List<org.kylebeep.legacyconnector.core.worldgen.OldChestList.Change<WeightedRandomChestContent>> absent = new ArrayList<>();
            for (int i = 0; i < changed.size(); i++) if (left.contains(changed.get(i))) absent.add(own.get(i));
            for (var c : absent) mine.addAll(info.mcc$putBack(c.game()));
            rest = changes.restWithout(absent, info.mcc$game(), info.mcc$kind);
            LOG.info("Legacy loot for {}: {} of the game's items taken out or changed", category, changed.size() - absent.size());
        }
        WeightedRandomChestContent[] hooked = mine.toArray(new WeightedRandomChestContent[0]);
        if (fields.length > 0) fields = ChestGenHooks.mcc$without(java.util.Arrays.asList(fields), List.of(GameChests1710.of(category))).toArray(new WeightedRandomChestContent[0]);
        WeightedRandomChestContent[] items = new WeightedRandomChestContent[hooked.length + fields.length];
        System.arraycopy(hooked, 0, items, 0, hooked.length);
        System.arraycopy(fields, 0, items, hooked.length, fields.length);
        var byTotal = new java.util.TreeMap<Integer, List<WeightedRandomChestContent>>();
        for (WeightedRandomChestContent c : items) if (c != null) byTotal.computeIfAbsent(info.mcc$total(c), t -> new ArrayList<>()).add(c);
        List<LootPool> pools = new ArrayList<>();
        double left = rest;
        byTotal.forEach((total, own) -> {
            LootPool pool = pool(category, registries, info, own, total, left);
            if (pool != null) pools.add(pool);
        });
        return pools;
    }

    private static LootPool pool(String category, HolderLookup.Provider registries, ChestGenHooks info, List<WeightedRandomChestContent> items, int total,
            double rest) {
        List<LootPoolEntryContainer.Builder<?>> entries = new ArrayList<>();
        int weight = 0;
        int rolled = 0;
        for (WeightedRandomChestContent c : items) {
            if (c.theItemId == null) continue;
            var legacyItem = c.theItemId.getItem();
            // Forge asks the item before the draw: its answer can give a weight even to an entry registered with zero weight.
            if (legacyItem != null && legacyItem.getClass() != ItemEnchantedBook.class && RolledChestEntry1710.rolls(legacyItem)) {
                entries.add(RolledChestEntry1710.builder(info, c));
                weight += Math.max(0, c.itemWeight);
                rolled++;
                continue;
            }
            if (c.itemWeight <= 0) continue; // a static entry with no weight is never drawn
            if (legacyItem instanceof ItemEnchantedBook) {
                entries.add(book(c, c.itemWeight, registries));
                weight += c.itemWeight;
                continue;
            }
            var item = stack(c, c.itemWeight);
            if (item == null) continue;
            entries.add(item);
            weight += c.itemWeight;
        }
        if (entries.isEmpty()) return null;
        OldChestDraws draws = OldChestDraws.of1710(category).drawn(info.getMin(), info.getMax());
        boolean now = total == draws.weight();
        if (!now) draws = draws.beside(total);
        if (rest != 1) draws = draws.beside((int) Math.round(draws.weight() * rest)); // the game's items that are left
        if (rolled == 0) LOG.info("Legacy loot for {}: {} entries, about {} stacks a chest", category, entries.size(), (float) draws.perChest(weight));
        else LOG.info("Legacy loot for {}: {} entries, {} rolled per chest", category, entries.size(), rolled);
        // named, so other mods' table edits can tell it apart (an unnamed pool took the generated name of the table's first pool)
        return draws.pool("legacyconnector:legacy_chest_loot" + (now ? "" : "_" + total), entries, weight);
    }
}
