package org.kylebeep.legacyconnector.v1_16_5.migrate;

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
    private volatile ReloadableServerResources resources;
    /** Weakly held: the instance stays until the next data load, longer than a server that stops. */
    private volatile java.lang.ref.WeakReference<MinecraftServer> server = new java.lang.ref.WeakReference<>(null);
    /** The instance of the latest server data load ({@link #loadResources}): 1.16 had one per load, which every accessor answered. */
    private static volatile ServerResources1165 current;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> current = null);
    }

    /**
     * 1.16's only constructor, {@code DataPackRegistries(Commands.EnvironmentType, int functionCompilationLevel)}: mods' constructor injections
     * capture these arguments, so the stand-in has this one constructor too. What it wraps is set afterwards ({@link #current}).
     */
    public ServerResources1165(net.minecraft.commands.Commands.CommandSelection selection, int functionLevel) {
    }

    /**
     * The instance of the current data load, given what the caller knows of it ({@code AddReloadListenerEvent.getDataPackRegistries()},
     * {@code MinecraftServer.getDataPackRegistries()}): the same object each time, as in 1.16, so that mods' constructor injections run once per load and
     * the state they attach to it stays. Only before any data load is one made here.
     */
    static ServerResources1165 current(ReloadableServerResources resources, MinecraftServer server) {
        ServerResources1165 c = current;
        if (c == null) {
            synchronized (ServerResources1165.class) {
                c = current;
                if (c == null) {
                    c = new ServerResources1165(selection(), 2);
                    current = c;
                }
            }
        }
        if (resources != null) c.resources = resources;
        if (server != null) c.server = new java.lang.ref.WeakReference<>(server);
        return c;
    }

    private MinecraftServer server() {
        MinecraftServer known = server.get();
        return known != null ? known : ServerLifecycleHooks.getCurrentServer();
    }

    public RecipeManager getRecipeManager() {
        return resources != null ? resources.getRecipeManager() : server().getRecipeManager();
    }

    /** 1.16 {@code getCommands()}. */
    public net.minecraft.commands.Commands getCommands() {
        return resources != null ? resources.getCommands() : server().getCommands();
    }

    /** 1.16 {@code getFunctionLibrary()}: of the data load this is; the running server answers functions by its own manager only. */
    public net.minecraft.server.ServerFunctionLibrary getFunctionLibrary() {
        return (resources != null ? resources : server().getServerResources().managers()).getFunctionLibrary();
    }

    /** 1.16 {@code updateGlobals()}: made the load's tags the game's; the game binds them to the registries itself. */
    public void updateGlobals() {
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
    public org.kylebeep.legacyconnector.v1_17_1.migrate.TagContainer1171 getTags() {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.tagManager(server());
    }

    /** 1.16 {@code getLootTables()}: the reload's loot tables (or the running server's). */
    public org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLootData getLootTables() {
        return resources != null ? org.kylebeep.legacyconnector.v1_20_1.migrate.Round11Compat.reloadableLootData(resources)
                : org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.getLootData(server());
    }

    /** 1.16 {@code getPredicateManager()}: predicates are loot data now, the same view as the loot tables. */
    public org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLootData getPredicateManager() {
        return getLootTables();
    }

    public void close() {
    }

    // --- 1.16 loadResources, for mixins into DataPackRegistries

    private static net.minecraft.commands.Commands.CommandSelection selection() {
        return net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer() ? net.minecraft.commands.Commands.CommandSelection.DEDICATED
                : net.minecraft.commands.Commands.CommandSelection.INTEGRATED;
    }

    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    /** The packs the current {@link #loadResources} handed to {@link #reload} (after mods' {@code @ModifyArg} on them). */
    private static final ThreadLocal<java.util.List<net.minecraft.server.packs.PackResources>> RELOADED = new ThreadLocal<>();
    /** Set while {@link #serverDataPacks} runs the legacy hooks on this thread. */
    private static final ThreadLocal<Boolean> IN_LOAD = new ThreadLocal<>();

    /**
     * The data packs of a server data load (world start, {@code /reload}), on their way into the game's resource manager (layer mixin
     * {@code ServerDataPacks1165Mixin}): 1.16 built a {@code DataPackRegistries} for each such load and handed it the packs in its static
     * {@code loadResources}. Mods' mixins into that class are on this stand-in now; running {@link #loadResources} here fires them at the same
     * point: constructor injections, and injections on the pack list ({@code @ModifyArg} on the {@code reload} call, mixin-targets.tsv {@code T} row),
     * whose answer is the list the game then loads. A failure in them leaves the packs as they were.
     */
    public static java.util.List<net.minecraft.server.packs.PackResources> serverDataPacks(java.util.List<net.minecraft.server.packs.PackResources> packs) {
        // a mod's hook may build a resource manager of its own over these packs (1.16 SimpleReloadableResourceManager): that is not a new data load
        if (IN_LOAD.get() != null) return packs;
        IN_LOAD.set(Boolean.TRUE);
        try {
            loadResources(packs, selection(), 2, Runnable::run, Runnable::run);
            java.util.List<net.minecraft.server.packs.PackResources> out = RELOADED.get();
            return out != null ? out : packs;
        } catch (Throwable t) {
            if (t instanceof VirtualMachineError fatal) throw fatal;
            LOG.error("A legacy 1.16 mod's hook into the server data load (DataPackRegistries.loadResources) failed; the data packs load as they were", t);
            return packs;
        } finally {
            RELOADED.remove();
            IN_LOAD.remove();
        }
    }

    /**
     * 1.16 {@code DataPackRegistries.loadResources(packs, commandSelection, functionLevel, background, main)}: a new instance (its constructor
     * injections run), then its resource manager's reload of {@code packs}, the call mods hook to change the list ({@link #reload}). The game's own
     * data load does the real reload; this answers the instance once the call was made.
     */
    public static java.util.concurrent.CompletableFuture<ServerResources1165> loadResources(java.util.List<net.minecraft.server.packs.PackResources> packs,
            net.minecraft.commands.Commands.CommandSelection selection, int functionLevel, java.util.concurrent.Executor background, java.util.concurrent.Executor main) {
        ServerResources1165 resources = new ServerResources1165(selection, functionLevel);
        current = resources;
        return reload(background, main, packs, java.util.concurrent.CompletableFuture.completedFuture(net.minecraft.util.Unit.INSTANCE)).thenApply(u -> resources);
    }

    /**
     * The call {@code resourceManager.reload(background, main, packs, initial)} of 1.16's {@code loadResources}, kept as this static call so that
     * mods' injections on it apply (an {@code @At} on the old call is moved here at translation): records the packs it is handed.
     */
    public static java.util.concurrent.CompletableFuture<net.minecraft.util.Unit> reload(java.util.concurrent.Executor background, java.util.concurrent.Executor main,
            java.util.List<net.minecraft.server.packs.PackResources> packs, java.util.concurrent.CompletableFuture<net.minecraft.util.Unit> initial) {
        // Direct legacy calls outside serverDataPacks have no consumer for the captured list.
        if (IN_LOAD.get() != null) RELOADED.set(packs);
        return initial;
    }

    /** 1.17's {@code tagManager} field (mods read its registries): the reload's own tag manager, or one over the running server's registries. */
    public static net.minecraft.tags.TagManager tagManager(ServerResources1165 self) {
        ReloadableServerResources r = self.resources;
        if (r != null) {
            for (Object listener : r.listeners()) if (listener instanceof net.minecraft.tags.TagManager t) return t;
        }
        return new net.minecraft.tags.TagManager(self.server().registryAccess());
    }
}
