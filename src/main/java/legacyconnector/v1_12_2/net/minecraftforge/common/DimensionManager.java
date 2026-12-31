package legacyconnector.v1_12_2.net.minecraftforge.common;

import java.util.Map;
import java.util.TreeMap;
import legacyconnector.v1_12_2.net.minecraft.world.DimensionType;

/**
 * Forge's dimension id table: which numeric dimension has which {@link DimensionType}. The vanilla three are registered from the
 * start; mod dimensions are recorded for the dimension bridge (1.12 world providers are not generated yet).
 */
public class DimensionManager {
    private static final Map<Integer, DimensionType> DIMENSIONS = new TreeMap<>();
    private static final java.util.Set<Integer> KEEP_LOADED = new java.util.HashSet<>();

    /** Every number used in this world, of dimensions that are gone too: {@link #getNextFreeDimId} never gives one twice. */
    private static final java.util.Set<Integer> USED = new java.util.TreeSet<>();

    /** The numbers this world used so far (null: only the registered ones); Forge read them from {@code level.dat} before it made the worlds. */
    public static synchronized void mcc$used(int[] ids) {
        USED.clear();
        for (int id : DIMENSIONS.keySet()) if (id >= 0) USED.add(id);
        if (ids != null) for (int id : ids) USED.add(id);
    }

    public static synchronized int[] mcc$used() {
        return USED.stream().mapToInt(Integer::intValue).toArray();
    }

    static {
        DIMENSIONS.put(0, DimensionType.OVERWORLD);
        DIMENSIONS.put(-1, DimensionType.NETHER);
        DIMENSIONS.put(1, DimensionType.THE_END);
    }

    public static synchronized void registerDimension(int id, DimensionType type) {
        if (type == null) throw new IllegalArgumentException("Failed to register dimension for id " + id + ": no type");
        if (DIMENSIONS.containsKey(id)) {
            // Forge threw here. Earlier Legacy Connector builds answered getNextFreeDimId() with 0, and mods saved that id in
            // their configs (AE2's storageDimensionID=0): keep the first registration rather than disable the mod.
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2").warn("Dimension id {} is already registered ({}); ignoring {} (fix the id in the mod's config)",
                    id, DIMENSIONS.get(id).getName(), type.getName());
            org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.registeredAgain(id);
            return;
        }
        DIMENSIONS.put(id, type);
        if (id >= 0) USED.add(id);
        NUMBERS.registered(id);
        org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.registered(id, type.getId());
        ON_NUMBERS.forEach(action -> action.accept(true)); // a modern dimension may have had this number
    }

    public static synchronized void unregisterDimension(int id) {
        if (!DIMENSIONS.containsKey(id)) throw new IllegalArgumentException("Failed to unregister dimension for id " + id + "; no provider registered");
        DIMENSIONS.remove(id);
    }

    /**
     * In Forge every world a mod could see was registered, so the running server's modern dimensions are too: mods ask this before they send
     * somebody to one, and before they take a number for a dimension of their own. The layer's own question is {@link #mcc$ownRegistered}.
     */
    public static synchronized boolean isDimensionRegistered(int dim) {
        if (DIMENSIONS.containsKey(dim)) return true;
        var levels = mcc$levels.get();
        if (levels == null) return mcc$servers.contains(dim);
        NUMBERS.number(levels, DimensionManager::own);
        return NUMBERS.isOf(dim, levels, DimensionManager::own);
    }

    /** Whether the number is the game's own or was registered by a 1.12.2 mod (not a modern dimension's). */
    public static synchronized boolean mcc$ownRegistered(int dim) {
        return DIMENSIONS.containsKey(dim);
    }

    /**
     * Every world a mod sees had a type in Forge, so one of a modern dimension, which no legacy mod registered, answers as well: the type its provider
     * names ({@code WorldProvider.getDimensionType}). Generators and world tick handlers ask this for whatever world they are handed.
     */
    public static DimensionType getProviderType(int dim) {
        DimensionType type;
        synchronized (DimensionManager.class) {
            type = DIMENSIONS.get(dim);
        }
        return mcc$providerType(type, type == null && mcc$loadedLevel(dim) != null, dim);
    }

    static DimensionType mcc$providerType(DimensionType registered, boolean loaded, int dim) {
        if (registered != null) return registered;
        if (loaded) return DimensionType.OVERWORLD;
        throw new IllegalArgumentException("Could not get provider type for dimension " + dim + ", does not exist");
    }

    public static synchronized Integer[] getIDs() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return new Integer[0];
        var loaded = new java.util.TreeSet<Integer>();
        for (var level : server.getAllLevels()) {
            var key = level.dimension();
            Integer id;
            if (key == net.minecraft.world.level.Level.OVERWORLD) id = 0;
            else if (key == net.minecraft.world.level.Level.NETHER) id = -1;
            else if (key == net.minecraft.world.level.Level.END) id = 1;
            else id = org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.idOf(key.location());
            // Only 1.12-registered worlds were exposed here before. Native-only worlds use a
            // separate ID bridge, so enumerating them would introduce incompatible synthetic IDs.
            if (id != null && DIMENSIONS.containsKey(id)) loaded.add(id);
        }
        return loaded.toArray(new Integer[0]);
    }

    public static synchronized Integer[] getStaticDimensionIDs() {
        return DIMENSIONS.keySet().toArray(new Integer[0]);
    }

    public static synchronized int[] getDimensions(DimensionType type) {
        return DIMENSIONS.entrySet().stream().filter(e -> e.getValue() == type).mapToInt(Map.Entry::getKey).toArray();
    }

    public static synchronized int getNextFreeDimId() {
        // the modern mods' dimensions have numbers too (mcc$idOf): a mod that got one of them would be sent to that dimension instead of its own
        var levels = mcc$levels.get();
        if (levels != null) NUMBERS.number(levels, DimensionManager::own);
        int next = 0;
        while (DIMENSIONS.containsKey(next) || USED.contains(next) || NUMBERS.reserved(next)) next++;
        return next;
    }

    public static synchronized boolean keepDimensionLoaded(int dim, boolean keep) {
        return keep ? KEEP_LOADED.add(dim) : KEEP_LOADED.remove(dim);
    }

    public static synchronized boolean shouldLoadSpawn(int dim) {
        DimensionType t = DIMENSIONS.get(dim);
        return KEEP_LOADED.contains(dim) || t != null && t.shouldLoadSpawn();
    }

    // ------------------------------------------------------------------ modern levels

    /** Numeric ids of modern dimensions that are not vanilla's, from 2 up (skipping the ids of 1.12.2 mods). */
    private static final org.kylebeep.legacyconnector.v1_12_2.dimension.ModernNumbers1122 NUMBERS = new org.kylebeep.legacyconnector.v1_12_2.dimension.ModernNumbers1122(
            org.kylebeep.legacyconnector.core.LegacyConfig::modernNumbers, DIMENSIONS::containsKey, USED::contains);

    /** The dimensions of the running server other than the game's three, those it is about to make included; null without a server (replaced by tests). */
    public static volatile java.util.function.Supplier<java.util.Set<net.minecraft.resources.ResourceLocation>> mcc$levels = org.kylebeep.legacyconnector.core.ServerDimensions::added;

    static {
        // the numbers belong to the world: the next one of the same session has its own
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(DimensionManager::forgetNumbers);
        // a player who leaves a world of this game: its server still saves it, with the numbers
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            if (mcc$levels.get() == null) forgetNumbers();
        });
    }

    private static synchronized void forgetNumbers() {
        NUMBERS.clear();
        mcc$used(null); // also the world's: the server joined next counts without them
        mcc$servers = java.util.Set.of();
        // the stopping server still answers here (NeoForge forgets it after the event): a listener that asked would number its dimensions for the next world
        ON_NUMBERS.forEach(action -> action.accept(false));
    }

    /** A dimension of a 1.12.2 mod, known by the number its mod gave it. */
    private static boolean own(net.minecraft.resources.ResourceLocation key) {
        return org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.idOf(key) != null;
    }

    /** The numbers of modern dimensions saved with the world that opens. */
    public static synchronized void mcc$modernNumbers(Map<String, Integer> saved) {
        NUMBERS.remember(saved);
        ON_NUMBERS.forEach(action -> action.accept(true));
    }

    public static synchronized Map<String, Integer> mcc$modernNumbers() {
        var levels = mcc$levels.get();
        if (levels != null) NUMBERS.number(levels, DimensionManager::own);
        return NUMBERS.toSave(DimensionManager::own);
    }

    /** On the client of a server elsewhere: the numbers of that server's modern dimensions. */
    private static java.util.Set<Integer> mcc$servers = java.util.Set.of();

    /** What a joining client is told. Numbers of dimensions whose mod is missing stay here. */
    public static synchronized Map<String, Integer> mcc$sentNumbers() {
        var levels = mcc$levels.get();
        if (levels == null) return Map.of();
        Map<String, Integer> out = mcc$modernNumbers();
        out.keySet().removeIf(key -> !levels.contains(net.minecraft.resources.ResourceLocation.parse(key)));
        return out;
    }

    public static synchronized void mcc$serversNumbers(Map<String, Integer> sent) {
        NUMBERS.fromServer(sent);
        mcc$servers = java.util.Set.copyOf(sent.values());
        ON_NUMBERS.forEach(action -> action.accept(true));
    }

    /**
     * Asked again whenever the numbers of modern dimensions become known or may have changed (true), or are forgotten (false: there is no world, and none may
     * be asked for a number); no mod's code.
     */
    private static final java.util.List<java.util.function.Consumer<Boolean>> ON_NUMBERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void mcc$onNumbers(java.util.function.Consumer<Boolean> action) {
        ((java.util.concurrent.CopyOnWriteArrayList<java.util.function.Consumer<Boolean>>) ON_NUMBERS).addIfAbsent(action);
    }

    /** The number of a dimension that the running server, or the one joined, has; null if it has none of that name, and outside a world. */
    public static synchronized Integer mcc$worldsNumber(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> key) {
        var levels = mcc$levels.get();
        if (levels != null) return levels.contains(key.location()) ? mcc$idOf(key) : null;
        if (mcc$servers.isEmpty()) return null;
        Integer known = NUMBERS.known(key.location());
        return known != null && mcc$servers.contains(known) ? known : null;
    }

    /** The legacy dimension id of a modern level key. The client of a server elsewhere was sent the numbers. */
    public static synchronized int mcc$idOf(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> key) {
        if (key == null || key == net.minecraft.world.level.Level.OVERWORLD) return 0;
        if (key == net.minecraft.world.level.Level.NETHER) return -1;
        if (key == net.minecraft.world.level.Level.END) return 1;
        Integer modId = org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.idOf(key.location());
        if (modId != null) return modId;
        Integer known = NUMBERS.known(key.location());
        if (known != null) return known;
        var levels = mcc$levels.get();
        if (levels != null) NUMBERS.number(levels, DimensionManager::own);
        return NUMBERS.number(key.location());
    }

    /** A loaded modern level, without causing a registered dimension to load. */
    public static net.minecraft.server.level.ServerLevel mcc$loadedLevel(int id) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        if (id == 0) return server.overworld();
        net.minecraft.server.level.ServerLevel first = null;
        for (var level : server.getAllLevels()) {
            var key = level.dimension();
            Integer known;
            if (key == net.minecraft.world.level.Level.NETHER) known = -1;
            else if (key == net.minecraft.world.level.Level.END) known = 1;
            else known = org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.idOf(key.location());
            if (known == null) {
                synchronized (DimensionManager.class) {
                    known = NUMBERS.known(key.location());
                }
            }
            if (known == null || known != id) continue;
            // Upgraded saves can load both the old numeric key and its named alias. Tick handlers
            // need the occupied level, not an empty alias that happened to be enumerated first.
            if (!level.players().isEmpty()) return level;
            if (first == null) first = level;
        }
        return first;
    }

    /** Resolve a destination, creating a registered runtime dimension when needed. */
    public static net.minecraft.server.level.ServerLevel mcc$level(int id) {
        var loaded = mcc$loadedLevel(id);
        if (loaded != null) return loaded;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        // a dimension a mod registered while the server runs (Galacticraft's planets, at server start): its world is made on first use
        return org.kylebeep.legacyconnector.v1_12_2.dimension.RuntimeDimensions1122.getOrCreate(server, id);
    }

    public static legacyconnector.v1_12_2.net.minecraft.world.WorldServer getWorld(int id) {
        var level = mcc$loadedLevel(id);
        return level == null ? null : (legacyconnector.v1_12_2.net.minecraft.world.WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
    }

    /** Forge's reset-unload-delay overload also only returns an already loaded world; a world waiting to be unloaded waits from the start again. */
    public static legacyconnector.v1_12_2.net.minecraft.world.WorldServer getWorld(int id, boolean resetUnloadDelay) {
        if (resetUnloadDelay) {
            synchronized (unloadQueue) {
                if (unloadQueue.contains(id)) TICKS_WAITED.remove(id);
            }
        }
        return getWorld(id);
    }

    public static legacyconnector.v1_12_2.net.minecraft.world.WorldServer[] getWorlds() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return new legacyconnector.v1_12_2.net.minecraft.world.WorldServer[0];
        java.util.List<legacyconnector.v1_12_2.net.minecraft.world.WorldServer> out = new java.util.ArrayList<>();
        for (var level : server.getAllLevels()) {
            out.add((legacyconnector.v1_12_2.net.minecraft.world.WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level));
        }
        return out.toArray(new legacyconnector.v1_12_2.net.minecraft.world.WorldServer[0]);
    }

    public static legacyconnector.v1_12_2.net.minecraft.world.WorldProvider getProvider(int id) {
        var world = getWorld(id);
        return world == null ? null : world.getProvider();
    }

    /** A new provider of the dimension's type (Forge: for a dimension that has no world yet). */
    public static legacyconnector.v1_12_2.net.minecraft.world.WorldProvider createProviderFor(int dim) {
        DimensionType type;
        synchronized (DimensionManager.class) {
            type = DIMENSIONS.get(dim);
        }
        // a dimension no legacy mod registered (a modern mod's level): a plain surface provider, as Forge's overworld default
        Class<?> cls = type == null ? null : type.mcc$providerClass();
        legacyconnector.v1_12_2.net.minecraft.world.WorldProvider provider;
        try {
            provider = cls == null ? (dim == -1 ? new legacyconnector.v1_12_2.net.minecraft.world.WorldProviderHell()
                    : dim == 1 ? new legacyconnector.v1_12_2.net.minecraft.world.WorldProviderEnd() : new legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface())
                    : (legacyconnector.v1_12_2.net.minecraft.world.WorldProvider) cls.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to create provider for dimension " + dim, e);
        }
        provider.setDimension(dim);
        return provider;
    }

    /** Modern levels are created by the server; a legacy dimension without one has no world to start. */
    public static void initDimension(int dim) {
        mcc$level(dim);
    }

    private static final it.unimi.dsi.fastutil.ints.IntSet unloadQueue = new it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet();
    /** Forge's {@code Dimension.ticksWaited} of each queued dimension. */
    private static final Map<Integer, Integer> TICKS_WAITED = new java.util.HashMap<>();
    private static boolean mcc$unloads;

    private static org.slf4j.Logger mcc$log() {
        return org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2");
    }

    /** Forge's rule, and the chunks modern mods or the game's command keep loaded. */
    private static boolean canUnloadWorld(legacyconnector.v1_12_2.net.minecraft.world.WorldServer world, net.minecraft.server.level.ServerLevel level, int id) {
        return ForgeChunkManager.getPersistentChunksFor(world).isEmpty()
                && level.players().isEmpty()
                && !world.getProvider().getDimensionType().shouldLoadSpawn()
                && !KEEP_LOADED.contains(id)
                && !org.kylebeep.legacyconnector.core.LevelUnloads.hasTickets(level);
    }

    /** Forge's: puts a world nobody needs on the list {@code unloadWorlds} works off at the end of the server tick. */
    public static void unloadWorld(int id) {
        var level = mcc$loadedLevel(id);
        if (level == null || !org.kylebeep.legacyconnector.core.LevelUnloads.unloadable(level)) return;
        var world = (legacyconnector.v1_12_2.net.minecraft.world.WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        synchronized (unloadQueue) {
            if (!canUnloadWorld(world, level, id)) return;
            if (unloadQueue.add(id)) mcc$log().debug("Queueing dimension {} to unload", id);
            if (mcc$unloads) return;
            mcc$unloads = true;
        }
        org.kylebeep.legacyconnector.core.LevelUnloads.queue(server -> mcc$unloadWorlds(), () -> {
            synchronized (unloadQueue) {
                unloadQueue.clear();
                TICKS_WAITED.clear();
            }
        });
    }

    private static void mcc$unloadWorlds() {
        java.util.List<net.minecraft.server.level.ServerLevel> ready = new java.util.ArrayList<>();
        synchronized (unloadQueue) {
            for (var it = unloadQueue.iterator(); it.hasNext();) {
                int id = it.nextInt();
                int waited = TICKS_WAITED.getOrDefault(id, 0);
                if (waited < ForgeModContainer.dimensionUnloadQueueDelay) {
                    TICKS_WAITED.put(id, waited + 1);
                    continue;
                }
                it.remove();
                TICKS_WAITED.remove(id);
                var level = mcc$loadedLevel(id);
                if (level == null || !canUnloadWorld((legacyconnector.v1_12_2.net.minecraft.world.WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level), level, id)) {
                    mcc$log().debug("Aborting unload for dimension {} as status changed", id);
                    continue;
                }
                ready.add(level);
            }
        }
        for (var level : ready) org.kylebeep.legacyconnector.core.LevelUnloads.unload(level, false);
    }

    public static java.io.File getCurrentSaveRootDirectory() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).normalize().toFile();
    }

    public static boolean isDimensionLoaded(int dim) {
        return mcc$loadedLevel(dim) != null;
    }

    /** Every registered dimension type with the ids registered for it. */
    public static synchronized java.util.Map<DimensionType, it.unimi.dsi.fastutil.ints.IntSortedSet> getRegisteredDimensions() {
        java.util.Map<DimensionType, it.unimi.dsi.fastutil.ints.IntSortedSet> out = new java.util.LinkedHashMap<>();
        DIMENSIONS.forEach((id, type) -> out.computeIfAbsent(type, t -> new it.unimi.dsi.fastutil.ints.IntRBTreeSet()).add((int) id));
        return out;
    }

    /**
     * No world: the dimension's one is unloaded (mods do that before they delete its folder). The server makes its levels itself, so a world handed in here is not
     * adopted: the real one, put back after a wrapper of a mod, never left.
     */
    public static void setWorld(int id, legacyconnector.v1_12_2.net.minecraft.world.WorldServer world, legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer server) {
        var level = world == null ? mcc$loadedLevel(id) : null;
        if (level != null) org.kylebeep.legacyconnector.core.LevelUnloads.drop(level);
    }
}
