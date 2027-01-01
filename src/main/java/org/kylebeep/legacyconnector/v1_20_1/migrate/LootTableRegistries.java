package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.RegistryLayer;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import org.kylebeep.legacyconnector.core.HostHas;

/**
 * The registries of the reload while its loot tables are parsed, for the {@code LootTableLoadEvent} handlers of legacy mods. Later NeoForge 21.1 builds hand
 * them over with each event; for the earlier ones they are kept from the start of the loot load, because the tables are parsed on worker threads.
 */
public final class LootTableRegistries {
    private static final boolean IN_EVENT = HostHas.method(LootTableLoadEvent.class, "getRegistries");

    private static volatile RegistryAccess loading;
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(LootTableRegistries::parsed);
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(LootTableRegistries::loadEnds);
    }

    private LootTableRegistries() {}

    public static void remember(LootTableLoadEvent event) {
        if (IN_EVENT) {
            MigrateContext.remember(of(event));
            return;
        }
        RegistryAccess registries = loading;
        if (registries != null) MigrateContext.remember(registries);
    }

    /** The registries for something added to the table of this event. They know every tag, also those that are bound only after the load. */
    public static HolderLookup.Provider of(LootTableLoadEvent event) {
        if (IN_EVENT) return event.getRegistries();
        RegistryAccess registries = loading;
        return tagAdding(registries != null ? registries : RegistryAccess.EMPTY);
    }

    /** What the game parses its loot tables with (ReloadableServerRegistries.EmptyTagLookupWrapper), and later builds hand to the event. */
    static HolderLookup.Provider tagAdding(RegistryAccess registries) {
        return new HolderLookup.Provider() {
            @Override
            public Stream<ResourceKey<? extends Registry<?>>> listRegistries() {
                return registries.listRegistries();
            }

            @Override
            public <T> Optional<HolderLookup.RegistryLookup<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
                return registries.<T>registry(key).map(Registry::asTagAddingLookup);
            }
        };
    }

    /** The registries of the loot load that is running, to its very end (tables built in code join it after the parsing), or null. */
    private static volatile RegistryAccess building;

    static RegistryAccess building() {
        return building;
    }

    public static void loadBegins(LayeredRegistryAccess<RegistryLayer> access) {
        building = access.getAccessForLoading(RegistryLayer.RELOADABLE);
        if (!IN_EVENT) loading = building;
    }

    public static void loadEnds() {
        building = null;
    }

    /** A load that failed never comes to its end: when it completes, however it does, nothing of it is kept. A later load keeps its own. */
    public static void endsWith(java.util.concurrent.CompletableFuture<?> load) {
        RegistryAccess mine = building;
        load.whenComplete((done, failure) -> {
            if (building == mine) building = null;
            if (loading == mine) loading = null;
        });
    }

    /** Every table is parsed: the registries are not held on to. */
    public static void parsed() {
        loading = null;
    }
}
