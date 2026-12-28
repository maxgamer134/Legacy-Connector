package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.util.context.ContextKeySet;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLootData;

/**
 * The parameters Fabric API's loot table events (loot api v2) had up to 1.20.4 and dropped: {@code (ResourceManager, LootDataManager, Identifier, ...)} is
 * {@code (RegistryKey, ...)} since. The events still fire at the same place, while the tables are loaded.
 */
public final class FabricLoot {
    private FabricLoot() {}

    /** The resources the running load reads. */
    public static ResourceManager resources(ResourceKey<LootTable> table) {
        return LegacyLootData.loadingResources();
    }

    /** The manager being filled: in 1.20.1 too it answered nothing of the load that was still going on. */
    public static LegacyLootData lootData(ResourceKey<LootTable> table) {
        return new LegacyLootData();
    }

    /** {@code ALL_LOADED}: the finished tables as the manager that held them. */
    public static LegacyLootData loaded(Registry<LootTable> tables) {
        return LegacyLootData.of(tables);
    }

    // ---- loot api v1's FabricLootPool and FabricLootSupplier: interfaces every pool and table had, so the types are the game's own here

    public static LootPool asVanilla(LootPool pool) {
        return pool;
    }

    public static List<LootPoolEntryContainer> getEntries(LootPool pool) {
        return pool.entries;
    }

    public static List<LootItemCondition> getConditions(LootPool pool) {
        return pool.conditions;
    }

    public static List<LootItemFunction> getFunctions(LootPool pool) {
        return LegacyLootPoolBuilder.functions(pool);
    }

    public static NumberProvider getRolls(LootPool pool) {
        return pool.getRolls();
    }

    public static LootTable asVanilla(LootTable table) {
        return table;
    }

    public static List<LootPool> getPools(LootTable table) {
        return table.pools;
    }

    public static List<LootItemFunction> getFunctions(LootTable table) {
        return table.functions;
    }

    public static ContextKeySet getType(LootTable table) {
        return table.getParamSet();
    }
}
