package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.util.context.ContextKeySet;

/**
 * Fabric API's {@code FabricLootSupplierBuilder} of loot api v1 (deprecated since 1.19, gone in 1.21): vanilla's builder that also takes finished parts.
 * It remembers what was added after {@link #track}, so a listener's additions can go into the builder of the event that replaced this api.
 */
public class LegacyLootTableBuilder extends LootTable.Builder {
    private List<LootPool> addedPools;
    private List<LootItemFunction> addedFunctions;

    protected LegacyLootTableBuilder() {}

    public static LegacyLootTableBuilder builder() {
        return new LegacyLootTableBuilder();
    }

    public static LegacyLootTableBuilder of(LootTable table) {
        return builder().copyFrom(table, true);
    }

    /** From here on additions are remembered. */
    LegacyLootTableBuilder track() {
        addedPools = new ArrayList<>();
        addedFunctions = new ArrayList<>();
        return this;
    }

    /** Puts what was added since {@link #track} into another builder. */
    void addTo(LootTable.Builder target) {
        for (LootPool pool : addedPools) target.withPool(new Built(pool));
        for (LootItemFunction function : addedFunctions) target.apply(() -> function);
    }

    boolean isUnchanged() {
        return addedPools.isEmpty() && addedFunctions.isEmpty();
    }

    @Override
    public LegacyLootTableBuilder withPool(LootPool.Builder pool) {
        return withPool(pool.build());
    }

    public LegacyLootTableBuilder pool(LootPool.Builder pool) {
        return withPool(pool.build());
    }

    public LegacyLootTableBuilder withPool(LootPool pool) {
        if (addedPools != null) addedPools.add(pool);
        super.withPool(new Built(pool));
        return this;
    }

    public LegacyLootTableBuilder type(ContextKeySet type) {
        setParamSet(type);
        return this;
    }

    @Override
    public LegacyLootTableBuilder apply(LootItemFunction.Builder function) {
        return withFunction(function.build());
    }

    public LegacyLootTableBuilder withFunction(LootItemFunction function) {
        if (addedFunctions != null) addedFunctions.add(function);
        super.apply(() -> function);
        return this;
    }

    public LegacyLootTableBuilder withPools(Collection<LootPool> pools) {
        pools.forEach(this::withPool);
        return this;
    }

    public LegacyLootTableBuilder withFunctions(Collection<LootItemFunction> functions) {
        functions.forEach(this::withFunction);
        return this;
    }

    /** The pools and functions of a finished table, without its type. */
    public LegacyLootTableBuilder copyFrom(LootTable table) {
        return copyFrom(table, false);
    }

    public LegacyLootTableBuilder copyFrom(LootTable table, boolean copyType) {
        withPools(table.pools);
        withFunctions(table.functions);
        if (copyType) type(table.getParamSet());
        return this;
    }

    /** A finished pool where the game takes a builder of one. */
    private static final class Built extends LootPool.Builder {
        private final LootPool pool;

        Built(LootPool pool) {
            this.pool = pool;
        }

        @Override
        public LootPool build() {
            return pool;
        }
    }
}
