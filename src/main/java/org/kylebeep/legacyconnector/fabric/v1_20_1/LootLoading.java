package org.kylebeep.legacyconnector.fabric.v1_20_1;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.api.loot.v2.LootTableEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;
import org.kylebeep.legacyconnector.core.WorldLocal;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLootData;

/**
 * Runs {@link LegacyLootLoadingCallback} in the two events that took its place. For one table Fabric API calls {@code REPLACE} and directly after it, on
 * the same thread, {@code MODIFY}: the listeners run in the first, where a table they set is the answer, and what they only added to the builder goes into
 * the second one's builder, so the table still counts as the data pack's own for other mods.
 */
final class LootLoading {
    /** What the listeners added to the table this thread is loading. */
    private static final WorldLocal<Pending> PENDING = new WorldLocal<>(null, true);

    private record Pending(ResourceKey<LootTable> key, LegacyLootTableBuilder additions) {}

    private LootLoading() {}

    static Event<LegacyLootLoadingCallback> create() {
        Event<LegacyLootLoadingCallback> event = EventFactory.createArrayBacked(LegacyLootLoadingCallback.class, callbacks -> (resources, manager, id, table, setter) -> {
            for (LegacyLootLoadingCallback callback : callbacks) callback.onLootTableLoading(resources, manager, id, table, setter);
        });
        LootTableEvents.REPLACE.register((key, original, source) -> {
            long started = PENDING.generation();
            PENDING.remove();
            LootTable[] set = new LootTable[1];
            LegacyLootTableBuilder additions = call(event, key, original, set);
            if (set[0] == null) PENDING.setIfCurrent(started, new Pending(key, additions));
            return set[0];
        });
        LootTableEvents.MODIFY.register((key, builder, source) -> {
            Pending pending = PENDING.get();
            PENDING.remove();
            // none when a listener set the table, or when another mod's REPLACE listener answered before this one was asked
            if (pending != null && pending.key.equals(key) && !pending.additions.isUnchanged()) pending.additions.addTo(builder);
        });
        return event;
    }

    private static LegacyLootTableBuilder call(Event<LegacyLootLoadingCallback> event, ResourceKey<LootTable> key, LootTable original, LootTable[] set) {
        LegacyLootTableBuilder builder = LegacyLootTableBuilder.of(original).track();
        event.invoker().onLootTableLoading(LegacyLootData.loadingResources(), new LegacyLootData(), key.location(), builder, table -> set[0] = table);
        return builder;
    }
}
