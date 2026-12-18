package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Minecraft 1.16's {@code ServerResources} (Forge's {@code DataPackRegistries}): the server's reloadable data. 1.18.2 replaced it by
 * {@code ReloadableServerResources}, which no longer holds the resource manager; forward stage A1 renames the class here
 * ({@code forward/1.16.5/mc-classes.tsv}). The resource manager is the running server's.
 */
public final class ServerResources1165 {
    private final ReloadableServerResources resources;
    private final MinecraftServer server;

    ServerResources1165(ReloadableServerResources resources, MinecraftServer server) {
        this.resources = resources;
        this.server = server;
    }

    private MinecraftServer server() {
        return server != null ? server : ServerLifecycleHooks.getCurrentServer();
    }

    public RecipeManager getRecipeManager() {
        return resources != null ? resources.getRecipeManager() : server().getRecipeManager();
    }

    public ServerAdvancementManager getAdvancements() {
        return resources != null ? resources.getAdvancements() : server().getAdvancements();
    }

    /**
     * The running server's resources as 1.16's reloadable manager: a mod may cast it and register a data loader on it, which then joins every later
     * data reload ({@link LateReloadListeners1165}).
     */
    public ResourceManager getResourceManager() {
        return new LateReloadListeners1165(() -> {
            MinecraftServer s = server();
            return s != null ? s.getResourceManager() : null;
        });
    }

    /** 1.16 {@code getTags()}: the game's tags (1.18 made them part of the registries). */
    public org.kylepitcock.legacyconnector.v1_17_1.migrate.TagContainer1171 getTags() {
        return org.kylepitcock.legacyconnector.v1_17_1.migrate.Tags1171.tagManager(server());
    }

    /** 1.16 {@code getLootTables()}: the reload's loot tables (or the running server's). */
    public org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyLootData getLootTables() {
        return resources != null ? org.kylepitcock.legacyconnector.v1_20_1.migrate.Round11Compat.reloadableLootData(resources)
                : org.kylepitcock.legacyconnector.v1_20_1.migrate.MiscCompat.getLootData(server());
    }

    /** 1.16 {@code getPredicateManager()}: predicates are loot data now, the same view as the loot tables. */
    public org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyLootData getPredicateManager() {
        return getLootTables();
    }

    public void close() {
    }
}
