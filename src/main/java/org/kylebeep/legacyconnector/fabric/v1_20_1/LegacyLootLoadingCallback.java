package org.kylebeep.legacyconnector.fabric.v1_20_1;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.storage.loot.LootTable;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLootData;

/** Fabric API's {@code LootTableLoadingCallback} of loot api v1 (deprecated since 1.19, gone in 1.21), called by {@link LootLoading}. */
@FunctionalInterface
public interface LegacyLootLoadingCallback {
    Event<LegacyLootLoadingCallback> EVENT = LootLoading.create();

    void onLootTableLoading(ResourceManager resources, LegacyLootData manager, Identifier id, LegacyLootTableBuilder table, LootTableSetter setter);

    /** Puts another table in the place of the one being loaded. */
    @FunctionalInterface
    interface LootTableSetter {
        void set(LootTable table);
    }
}
