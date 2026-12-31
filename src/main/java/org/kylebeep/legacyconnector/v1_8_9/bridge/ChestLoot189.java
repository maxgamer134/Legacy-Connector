package org.kylebeep.legacyconnector.v1_8_9.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.WeightedRandomChestContent;
import legacyconnector.v1_12_2.net.minecraftforge.common.ChestGenHooks;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.SetComponentsFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.core.worldgen.GameChestLoot;
import org.kylebeep.legacyconnector.core.worldgen.OldChestDraws;
import org.kylebeep.legacyconnector.core.worldgen.OldChestList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.8.9 mods add their items to structure chests through {@code ChestGenHooks.addItem}, as 1.7.10 mods do: each category becomes an extra pool on the
 * modern loot table of the structure, with the rolls 1.8.9 would have given the entries next to vanilla's (see {@code ChestLootBridge1710}).
 */
public final class ChestLoot189 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ChestLoot");
    /** Set when a mod first touches {@code ChestGenHooks}: without one, none of the 1.12.2 shim is loaded for a loot table. */
    private static volatile boolean used;

    /** Category to loot table; the names are the constants of {@code ChestGenHooks}, spelled out so that reading the map loads no shim class. */
    private static final Map<String, String> TABLES = Map.ofEntries(
            Map.entry("dungeonChest", "minecraft:chests/simple_dungeon"),
            Map.entry("mineshaftCorridor", "minecraft:chests/abandoned_mineshaft"),
            Map.entry("pyramidDesertyChest", "minecraft:chests/desert_pyramid"),
            Map.entry("pyramidJungleChest", "minecraft:chests/jungle_temple"),
            Map.entry("pyramidJungleDispenser", "minecraft:chests/jungle_temple_dispenser"),
            Map.entry("strongholdCorridor", "minecraft:chests/stronghold_corridor"),
            Map.entry("strongholdLibrary", "minecraft:chests/stronghold_library"),
            Map.entry("strongholdCrossing", "minecraft:chests/stronghold_crossing"),
            Map.entry("villageBlacksmith", "minecraft:chests/village/village_weaponsmith"),
            Map.entry("bonusChest", "minecraft:chests/spawn_bonus_chest"),
            Map.entry("netherFortress", "minecraft:chests/nether_bridge"));

    private ChestLoot189() {}

    public static void used() {
        used = true;
    }

    /** The modern loot table of a chest category, or null (mod categories; the jungle dispenser is not a chest). */
    public static String tableFor(String category) {
        return category == null || category.equals("pyramidJungleDispenser") ? null : TABLES.get(category);
    }

    public static void register(IEventBus gameBus) {
        gameBus.addListener((LootTableLoadEvent e) -> {
            if (!used) return;
            String name = e.getName().toString();
            for (var entry : TABLES.entrySet()) {
                if (!name.equals(entry.getValue())) continue;
                try {
                    write(entry.getKey(), e.getTable(), org.kylebeep.legacyconnector.v1_20_1.migrate.LootTableRegistries.of(e));
                } catch (RuntimeException | LinkageError ex) {
                    LOG.warn("Could not add the 1.8.9 loot of {} to {}: {}", entry.getKey(), name, ex.toString());
                }
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> LootItemConditionalFunction.Builder<?> component(DataComponentType<T> type, Object value) {
        return SetComponentsFunction.setComponent(type, (T) value);
    }

    /** An entry with the stack it holds; null for one of nothing. */
    private static LootItem.Builder<?> stack(WeightedRandomChestContent c, int weight) {
        var one = c.theItemId.copy();
        one.setCount(1); // a template of size 0 is one too: the entry says how many
        var stack = Stacks1122.toModern(one);
        if (stack.isEmpty()) return null;
        int min = Math.max(1, c.minStackSize);
        var item = LootItem.lootTableItem(stack.getItem()).setWeight(weight)
                .apply(SetItemCountFunction.setCount(UniformGenerator.between(min, Math.max(min, c.maxStackSize))));
        // the stack's data (NBT, damage) comes with it
        for (var component : stack.getComponentsPatch().entrySet()) {
            if (component.getValue().isPresent()) item.apply(component(component.getKey(), component.getValue().get()));
        }
        return item;
    }

    /** The enchanted book of the game's own list: enchanted at level 30 in each chest, with what the enchanting table has. */
    private static LootItem.Builder<?> book(WeightedRandomChestContent c, int weight, HolderLookup.Provider registries) {
        int min = Math.max(1, c.minStackSize);
        return LootItem.lootTableItem(net.minecraft.world.item.Items.BOOK).setWeight(weight)
                .apply(new EnchantWithLevelsFunction.Builder(ConstantValue.exactly(30.0F)).fromOptions(
                        registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(EnchantmentTags.IN_ENCHANTING_TABLE)))
                .apply(SetItemCountFunction.setCount(UniformGenerator.between(min, Math.max(min, c.maxStackSize))));
    }

    /** Puts what mods made of the category into the modern table: the game's own items as rare as they left them, and their own in a pool beside. */
    public static void write(String category, LootTable table, HolderLookup.Provider registries) {
        LootPool pool = pool(category, table, registries);
        if (pool != null) table.addPool(pool);
    }

    private static boolean isBook(WeightedRandomChestContent c) {
        return c.theItemId.mcc$item() == legacyconnector.v1_12_2.net.minecraft.init.Items.ENCHANTED_BOOK;
    }

    public static LootPool pool(String category) {
        return pool(category, null, null);
    }

    private static LootPool pool(String category, LootTable table, HolderLookup.Provider registries) {
        ChestGenHooks info = ChestGenHooks.mcc$existing(category);
        if (info == null) return null;
        var changes = info.mcc$changes();
        List<WeightedRandomChestContent> mine = new ArrayList<>(changes.added());
        double rest = changes.rest();
        if (table != null && !changes.changed().isEmpty()) {
            var own = changes.changed().stream().filter(c -> c.game().theItemId != null).toList();
            var changed = own.stream().map(c -> {
                var one = c.game().theItemId.copy();
                one.setCount(1);
                return new GameChestLoot.Change(Stacks1122.toModern(one).getItem(), isBook(c.game()), c.share(), c.back().stream().map(b ->
                        new GameChestLoot.Back(b.share(), w -> isBook(b.entry()) ? book(b.entry(), w, registries) : stack(b.entry(), w))).toList());
            }).toList();
            var left = GameChestLoot.apply(table, changed);
            List<OldChestList.Change<WeightedRandomChestContent>> absent = new ArrayList<>();
            for (int i = 0; i < changed.size(); i++) if (left.contains(changed.get(i))) absent.add(own.get(i));
            for (var c : absent) mine.addAll(info.mcc$putBack(c.game())); // the modern table does not have it: the mod's own entry
            rest = changes.restWithout(absent, info.mcc$game(), ChestGenHooks.MCC$KIND);
            LOG.info("1.8.9 loot for {}: {} of the game's items taken out or changed", category, changed.size() - absent.size());
        }
        List<LootPoolEntryContainer.Builder<?>> entries = new ArrayList<>();
        int weight = 0;
        int added = 0;
        for (WeightedRandomChestContent c : mine) {
            if (c == null || c.theItemId == null || c.itemWeight <= 0) continue; // a weight of 0 was never drawn
            var item = stack(c, c.itemWeight);
            if (item == null) continue;
            entries.add(item);
            weight += c.itemWeight;
            added++;
        }
        if (added == 0) return null;
        OldChestDraws draws = OldChestDraws.of189(category).drawn(info.getMin(), info.getMax());
        if (rest != 1) draws = draws.beside((int) Math.round(draws.weight() * rest)); // the game's items that are left
        LOG.info("1.8.9 loot for {}: {} entries, about {} stacks a chest", category, added, (float) draws.perChest(weight));
        return draws.pool("legacyconnector:legacy_chest_loot_189", entries, weight);
    }
}
