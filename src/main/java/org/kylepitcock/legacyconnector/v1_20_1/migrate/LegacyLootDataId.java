package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootDataType;

/**
 * Stands in for {@code net.minecraft.world.level.storage.loot.LootDataId} (1.20.1, removed in 1.20.5): the key of one loaded loot table, predicate or
 * item modifier ({@code record LootDataId<T>(LootDataType<T> type, ResourceLocation location)}). 1.21.1 keys them by registry ({@code ResourceKey}); the
 * 1.20.1 loot data manager's map of loaded elements is kept by {@link LegacyLootData} with these keys, so a mod adding its own loot tables to that map
 * (a library registering code-built tables when the loot data reloads) adds them to 1.21.1's loot registries.
 */
public final class LegacyLootDataId<T> {
    private final LootDataType<T> type;
    private final ResourceLocation location;

    @SuppressWarnings("unchecked")
    public LegacyLootDataId(LootDataType<?> type, ResourceLocation location) {
        this.type = (LootDataType<T>) type;
        this.location = location;
    }

    public LootDataType<T> type() {
        return type;
    }

    public ResourceLocation location() {
        return location;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof LegacyLootDataId<?> other && other.type == type && other.location.equals(location);
    }

    @Override
    public int hashCode() {
        return 31 * System.identityHashCode(type) + location.hashCode();
    }

    @Override
    public String toString() {
        return "LootDataId[type=" + type + ", location=" + location + "]";
    }
}
