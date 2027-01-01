package legacyconnector.v1_7_10.net.minecraftforge.common;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraft.world.WorldServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Forge's dimension registry. Provider types and dimension ids that mods register are recorded (mods probe for free
 * ids and loop until registration succeeds); the vanilla dimensions 0, -1 and 1 are the running server's levels.
 * Mod dimensions registered during loading are data pack dimensions; those registered later get a level on first use
 * ({@code initDimension}, {@code worldServerForDimension}; see RuntimeDimensions).
 */
public class DimensionManager {
    /** FML's name and type (HEE reads the table by reflection to verify its End provider replaced the vanilla one). */
    private static final java.util.Hashtable<Integer, Class<?>> providers = new java.util.Hashtable<>();
    private static final Map<Integer, Boolean> SPAWN_LOADED = new ConcurrentHashMap<>();
    /** FML's dimension id to provider type table. */
    public static final java.util.Hashtable<Integer, Integer> dimensions = new java.util.Hashtable<>();
    private static final Map<Integer, Integer> DIMENSIONS = dimensions;
    /** Ids the world's save recorded as used (Forge keeps them so ids of removed dimensions are not handed out again). */
    private static final java.util.BitSet dimensionMap = new java.util.BitSet();

    static {
        providers.put(0, legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface.class);
        providers.put(-1, legacyconnector.v1_7_10.net.minecraft.world.WorldProviderHell.class);
        providers.put(1, legacyconnector.v1_7_10.net.minecraft.world.WorldProviderEnd.class);
        DIMENSIONS.put(0, 0);
        DIMENSIONS.put(-1, -1);
        DIMENSIONS.put(1, 1);
    }

    /** Dimension (or provider type) id -> legacy id of the mod that registered it (the active mod then), for dimension names. */
    private static final Map<Integer, String> OWNERS = new ConcurrentHashMap<>();

    private static void mcc$recordOwner(int id) {
        String owner = mcc$registeringMod();
        if (owner != null) OWNERS.putIfAbsent(id, owner);
    }

    /**
     * The mod registering now: the active mod of this version, else the nearest legacy mod on the stack (registrations when the server starts or
     * during play), which is also the one {@link #isDimensionRegistered} takes for the asking mod; a mod of another version that is active
     * only when no mod's code is on the stack.
     */
    private static String mcc$registeringMod() {
        try {
            var own = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
            if (own != null && own.getModId() != null) return own.getModId();
            String caller = org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.callerMod();
            if (caller != null) return caller;
            var other = legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().activeModContainer();
            return other == null ? null : other.getModId();
        } catch (RuntimeException | LinkageError e) {
            return null; // none known
        }
    }

    /** The internal id of a dimension id a mod passed (see DimensionIds: only an id two mods registered depends on the caller). */
    public static int mcc$resolve(int dim) {
        return org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.DIMENSIONS.resolve(dim, null);
    }

    /** The id mods see for an internal dimension id. */
    public static int mcc$legacyId(int internal) {
        return org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.DIMENSIONS.legacyOf(internal);
    }

    /** True if internal dimension id {@code internal} is registered (the layer's own question, no caller view). */
    public static boolean mcc$registered(int internal) {
        synchronized (DIMENSIONS) {
            return DIMENSIONS.containsKey(internal);
        }
    }

    /**
     * The legacy id of the mod that registered dimension {@code id} (or its provider type): the mod active while it registered it, else the
     * mod whose jar holds the provider class; null if neither is known.
     */
    public static String mcc$owner(int id) {
        String owner = OWNERS.get(id);
        if (owner != null) return owner;
        Integer type;
        synchronized (DIMENSIONS) {
            type = DIMENSIONS.get(id);
        }
        if (type != null && OWNERS.containsKey(type)) return OWNERS.get(type);
        Class<?> provider = mcc$modDimensions().get(id);
        if (provider == null) return null;
        try {
            for (var record : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
                Class<?> main = record.mainClass;
                if (main == null) continue;
                boolean same = provider.getModule().isNamed() ? main.getModule() == provider.getModule() : main.getClassLoader() == provider.getClassLoader();
                if (same) {
                    OWNERS.putIfAbsent(id, record.legacyId);
                    return record.legacyId;
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // unknown
        }
        return null;
    }

    public static boolean registerProviderType(int id, Class<?> provider, boolean keepLoaded) {
        // the provider class tells whose type it is; a type id another mod holds becomes a hidden one (DimensionIds)
        String owner = org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.ownerOf(provider);
        if (owner == null) owner = mcc$registeringMod();
        int internal = id;
        synchronized (DIMENSIONS) {
            Class<?> held = providers.get(id);
            if (held != null) {
                String holder = mcc$owner(id);
                if (owner == null || holder == null || org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.sameOwner(owner, holder) || org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.TYPES.holds(id, owner)) return false;
                internal = org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.TYPES.hide(id, owner, providers::containsKey);
            } else {
                org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.TYPES.first(id, owner);
            }
            providers.put(internal, provider);
        }
        if (owner != null) OWNERS.putIfAbsent(internal, owner);
        else mcc$recordOwner(internal);
        SPAWN_LOADED.put(internal, keepLoaded);
        return true;
    }

    public static int[] unregisterProviderType(int providerId) {
        providerId = org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.TYPES.resolve(providerId, null);
        if (providers.remove(providerId) == null) return new int[0];
        // Forge only reports the dimensions of the type; they stay registered. Mods that replace a provider (the overworld's,
        // type 0) unregister the type and register their own under the same id, and removing the dimensions unregistered
        // the overworld (Mystcraft then took its home dimension for dead and failed every login).
        List<Integer> dims = new ArrayList<>();
        synchronized (DIMENSIONS) {
            for (var e : DIMENSIONS.entrySet()) if (e.getValue() == providerId) dims.add(mcc$legacyId(e.getKey()));
        }
        return dims.stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * Reads the used dimension ids a world's save recorded ({@code DimensionArray}: one bit per id), or, with no data, those registered now.
     * The ids stay reserved for {@link #getNextFreeDimId}.
     */
    public static void loadDimensionDataMap(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound compound) {
        dimensionMap.clear();
        if (compound == null) {
            synchronized (DIMENSIONS) {
                for (int id : DIMENSIONS.keySet()) mcc$use(id);
            }
            return;
        }
        int[] words = compound.getIntArray("DimensionArray");
        for (int i = 0; i < words.length; i++) {
            for (int j = 0; j < 32; j++) {
                if ((words[i] & 1 << j) != 0) dimensionMap.set(i * 32 + j);
            }
        }
    }

    /** The numbers this world used so far (null: only the registered ones); Forge read them from {@code level.dat} before it made the worlds. */
    public static void mcc$used(int[] ids) {
        synchronized (DIMENSIONS) {
            loadDimensionDataMap(null);
            if (ids != null) for (int id : ids) mcc$use(id);
        }
    }

    public static int[] mcc$used() {
        synchronized (DIMENSIONS) {
            return dimensionMap.stream().toArray();
        }
    }

    private static void mcc$use(int id) {
        if (id >= 0 && id < org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.HIDDEN_BASE) dimensionMap.set(id);
    }

    public static void init() {
    }

    /** Dimension id -> provider class of every mod dimension registered so far (vanilla's 0, -1 and 1 excluded). */
    public static Map<Integer, Class<?>> mcc$modDimensions() {
        Map<Integer, Class<?>> out = new TreeMap<>();
        synchronized (DIMENSIONS) {
            for (var e : DIMENSIONS.entrySet()) {
                int id = e.getKey();
                if (id == 0 || id == -1 || id == 1) continue;
                Class<?> provider = providers.get(e.getValue());
                if (provider != null) out.put(id, provider);
            }
            // Mods such as Galacticraft register their planets' dimensions only when the server starts, long after the
            // dimension data is written: a provider type nobody has a dimension for gets one under its own id (the id
            // those mods register it under).
            for (var e : providers.entrySet()) {
                int id = e.getKey();
                if (id == 0 || id == -1 || id == 1 || DIMENSIONS.containsKey(id) || DIMENSIONS.containsValue(id)) continue;
                out.putIfAbsent(id, e.getValue());
            }
        }
        return out;
    }

    /**
     * The mod's provider class of a type whose own id is no dimension's, else null. The level such a type got under its id ({@link #mcc$modDimensions})
     * stays what it is when a dimension of the type is registered under another id later (Mystcraft: with the first age that is made).
     */
    public static Class<?> mcc$typeWithoutDimension(int id) {
        if (id == 0 || id == -1 || id == 1 || mcc$registered(id)) return null;
        return providers.get(id);
    }

    /**
     * The mod class that took over a vanilla dimension (it unregistered the provider type and registered its own, as the
     * End overhauls do) and brings its own chunk generator, else null.
     */
    public static Class<?> mcc$replacedGeneratorProvider(int id) {
        Class<?> provider = mcc$providerClassOf(id);
        for (Class<?> c = provider; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "createChunkGenerator")) return provider;
        }
        return null;
    }

    /** The provider class registered for a dimension now; null when the dimension or its type is not registered. */
    public static Class<?> mcc$providerClassOf(int id) {
        synchronized (DIMENSIONS) {
            Integer type = DIMENSIONS.get(id);
            return type == null ? null : providers.get(type);
        }
    }

    public static void registerDimension(int id, int providerType) {
        String owner = mcc$registeringMod();
        int type = org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.TYPES.resolve(providerType, owner);
        if (!providers.containsKey(type)) {
            throw new IllegalArgumentException(String.format("Failed to register dimension for id %d, provider type %d does not exist", id, providerType));
        }
        int internal = id;
        synchronized (DIMENSIONS) {
            if (DIMENSIONS.containsKey(id)) {
                // another mod's id: this mod gets it as a hidden id (DimensionIds); the same mod twice, or an unknown mod, is Forge's error
                String holder = mcc$owner(id);
                if (owner == null || holder == null || org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.sameOwner(owner, holder) || org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.DIMENSIONS.holds(id, owner) || id == 0 || id == -1 || id == 1) {
                    throw new IllegalArgumentException(String.format("Failed to register dimension for id %d, One is already registered", id));
                }
                internal = org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.DIMENSIONS.hide(id, owner, DIMENSIONS::containsKey);
            } else {
                org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.DIMENSIONS.first(id, owner);
            }
            DIMENSIONS.put(internal, type);
            mcc$use(internal);
        }
        if (owner != null) OWNERS.putIfAbsent(internal, owner);
        org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.registered(internal, type);
    }

    public static void unregisterDimension(int id) {
        id = mcc$resolve(id);
        org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.DIMENSIONS.remove(id);
        synchronized (DIMENSIONS) {
            if (!DIMENSIONS.containsKey(id)) {
                throw new IllegalArgumentException(String.format("Failed to unregister dimension for id %d; No provider registered", id));
            }
            DIMENSIONS.remove(id);
        }
        // the next world's dimension of this id may be another mod's (the owner of a provider type of the same id stays)
        if (!providers.containsKey(id)) OWNERS.remove(id);
    }

    /**
     * As the asking mod sees it: an id only other mods registered is free for it (it may register it and gets a hidden id, DimensionIds).
     * Asked with nobody's code on the stack, the global answer.
     *
     * <p>In Forge every world a mod could see was registered, so the running server's modern dimensions are too, under the number their provider has.
     * One a mod used for a dimension of its own in this world stays free for that mod. The layer's own question is {@link #mcc$registered}.
     */
    public static boolean isDimensionRegistered(int dim) {
        boolean registered;
        synchronized (DIMENSIONS) {
            registered = DIMENSIONS.containsKey(dim);
            if (!registered && dim >= 0 && dimensionMap.get(dim)) return false;
        }
        if (!registered) return mcc$modernIds().contains(dim);
        if (dim == 0 || dim == -1 || dim == 1 || dim >= org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.HIDDEN_BASE) return true;
        String asking = org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.callerMod();
        if (asking == null) return true;
        String holder = mcc$owner(dim);
        return holder == null || org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.sameOwner(asking, holder) || org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.DIMENSIONS.holds(dim, asking);
    }

    /**
     * Every world a mod sees had a type in Forge, so one of a modern dimension, which no legacy mod registered, answers as well: with its own number,
     * which is no other dimension's type. Generators and world tick handlers ask this for whatever world they are handed.
     */
    public static int getProviderType(int dim) {
        int internal = mcc$resolve(dim);
        synchronized (DIMENSIONS) {
            Integer type = DIMENSIONS.get(internal);
            if (type != null) return org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.TYPES.legacyOf(type);
        }
        return mcc$unregisteredType(getWorld(dim) != null, dim);
    }

    static int mcc$unregisteredType(boolean loaded, int dim) {
        if (loaded) return dim;
        throw new IllegalArgumentException(String.format("Could not get provider type for dimension %d, does not exist", dim));
    }

    public static WorldProvider getProvider(int dim) {
        WorldServer w = getWorld(dim);
        return w == null ? null : World.mcc$get$provider(w);
    }

    public static Integer[] getIDs() {
        List<Integer> ids = new ArrayList<>();
        for (WorldServer w : getWorlds()) ids.add(World.mcc$get$provider(w).dimensionId);
        return ids.toArray(Integer[]::new);
    }

    public static Integer[] getStaticDimensionIDs() {
        java.util.TreeSet<Integer> ids = new java.util.TreeSet<>();
        synchronized (DIMENSIONS) {
            for (int id : DIMENSIONS.keySet()) ids.add(mcc$legacyId(id));
        }
        return ids.toArray(Integer[]::new);
    }

    public static int getNextFreeDimId() {
        java.util.Set<Integer> modern = mcc$modernIds();
        synchronized (DIMENSIONS) {
            int next = 0;
            while (DIMENSIONS.containsKey(next) || dimensionMap.get(next) || modern.contains(next)) next++;
            return next;
        }
    }

    /** The dimensions of the running server other than the game's three; null without a server (replaced by tests). */
    public static volatile java.util.function.Supplier<java.util.Set<net.minecraft.resources.ResourceLocation>> mcc$levels =
            org.kylebeep.legacyconnector.core.ServerDimensions::added;

    /** The numbers of the running server's dimensions that no 1.7.10 mod registered ({@code WorldProvider.mcc$internalId}: made from the name, the same in every world). */
    private static java.util.Set<Integer> mcc$modernIds() {
        return mcc$levels.get() == null ? mcc$servers : java.util.Set.copyOf(mcc$modernNumbers().values());
    }

    /** On the client of a server elsewhere: the numbers of that server's modern dimensions. */
    private static volatile java.util.Set<Integer> mcc$servers = java.util.Set.of();

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(DimensionManager::mcc$forgetNumbers);
        // a player who leaves a world of this game: its server still saves it, with the numbers
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            if (mcc$levels.get() == null) mcc$forgetNumbers();
        });
    }

    private static void mcc$forgetNumbers() {
        mcc$used(null);
        mcc$servers = java.util.Set.of();
    }

    public static void mcc$serversNumbers(Map<String, Integer> sent) {
        mcc$servers = java.util.Set.copyOf(sent.values());
    }

    public static Map<String, Integer> mcc$modernNumbers() {
        var levels = mcc$levels.get();
        if (levels == null) return Map.of();
        Map<String, Integer> out = new TreeMap<>();
        for (var key : levels) {
            if (org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.idOf(key) != null) continue;
            out.put(key.toString(), WorldProvider.mcc$internalId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, key)));
        }
        return out;
    }

    /**
     * No world: the dimension's one is unloaded (mods do that before they delete its folder). The server makes its levels itself, so a world handed in here is not
     * adopted: the real one, put back after a wrapper of a mod, never left.
     */
    public static void setWorld(int id, WorldServer world) {
        MinecraftServer server = world == null ? ServerLifecycleHooks.getCurrentServer() : null;
        ServerLevel level = server == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.DimensionBridge.loaded(server, id);
        if (level != null) org.kylebeep.legacyconnector.core.LevelUnloads.drop(level);
    }

    public static WorldServer getWorld(int id) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        ServerLevel level = org.kylebeep.legacyconnector.v1_7_10.bridge.DimensionBridge.loaded(server, id);
        return level != null && World.mcc$wrap(level) instanceof WorldServer w ? w : null;
    }

    public static WorldServer[] getWorlds() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return new WorldServer[0];
        List<WorldServer> out = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            if (World.mcc$wrap(level) instanceof WorldServer w) out.add(w);
        }
        return out.toArray(WorldServer[]::new);
    }

    public static void initDimension(int dim) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) org.kylebeep.legacyconnector.v1_7_10.dimension.RuntimeDimensions.getOrCreate(server, mcc$resolve(dim));
    }

    /** Dimensions to unload at the end of the tick, and whether chunk loading tickets do not hold them back. */
    private static final Map<Integer, Boolean> unloadQueue = new java.util.LinkedHashMap<>();
    private static boolean mcc$unloads;

    /**
     * Forge's: the world is only put on a list here; {@code unloadWorlds} works it off at the end of the server tick. Forge unloaded a world
     * with players or chunk loading tickets inside too, which left them in a world the server no longer knew. Here the request waits for them,
     * and is dropped when a player enters after it: in Forge that player got the world made again, and the old request did not reach it.
     */
    public static void unloadWorld(int id) {
        mcc$unloadWorld(id, false);
    }

    public static void mcc$unloadWorld(int id, boolean despiteTickets) {
        int internal = mcc$resolve(id);
        synchronized (unloadQueue) {
            unloadQueue.merge(internal, despiteTickets, Boolean::logicalOr);
            if (mcc$unloads) return;
            mcc$unloads = true;
        }
        org.kylebeep.legacyconnector.core.LevelUnloads.queue(DimensionManager::mcc$unloadWorlds, () -> {
            synchronized (unloadQueue) {
                unloadQueue.clear();
                WAITING_FOR.clear();
            }
        });
    }

    /** Who was inside at the last look at a request that waits. */
    private static final Map<Integer, java.util.Set<java.util.UUID>> WAITING_FOR = new java.util.HashMap<>();

    /** Whether somebody entered since the last look at the waiting request for the world {@code id}; the first look only notes who is inside. */
    public static boolean mcc$enteredSince(int id, java.util.Set<java.util.UUID> inside) {
        synchronized (unloadQueue) {
            var before = WAITING_FOR.put(id, inside);
            if (before == null || before.containsAll(inside)) return false;
            WAITING_FOR.remove(id);
            return true;
        }
    }

    private static void mcc$unloadWorlds(MinecraftServer server) {
        Map<Integer, Boolean> asked;
        synchronized (unloadQueue) {
            if (unloadQueue.isEmpty()) return;
            asked = new java.util.LinkedHashMap<>(unloadQueue);
            unloadQueue.clear();
        }
        for (var e : asked.entrySet()) {
            int id = e.getKey();
            ServerLevel level = org.kylebeep.legacyconnector.v1_7_10.bridge.DimensionBridge.loadedInternal(server, id);
            if (level == null) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Dimensions").warn("Unexpected world unload - world {} is already unloaded", mcc$legacyId(id));
                synchronized (unloadQueue) {
                    WAITING_FOR.remove(id);
                }
                continue;
            }
            if (!org.kylebeep.legacyconnector.core.LevelUnloads.unloadable(level)) continue;
            boolean held = !e.getValue() && !ForgeChunkManager.getPersistentChunksFor(World.mcc$wrap(level)).isEmpty();
            if (held || org.kylebeep.legacyconnector.core.LevelUnloads.unload(level, e.getValue()) == org.kylebeep.legacyconnector.core.LevelUnloads.Result.IN_USE) {
                // a mod that asks despite tickets waits for the unload itself and has no other way on: its request stays
                if (!e.getValue() && mcc$enteredSince(id, org.kylebeep.legacyconnector.core.LevelUnloads.inside(level))) continue;
                synchronized (unloadQueue) {
                    unloadQueue.merge(id, e.getValue(), Boolean::logicalOr);
                }
            } else {
                synchronized (unloadQueue) {
                    WAITING_FOR.remove(id);
                }
            }
        }
    }

    public static WorldProvider createProviderFor(int dim) {
        WorldServer w = getWorld(dim);
        if (w != null) return World.mcc$get$provider(w);
        // Not loaded (mods ask during init): a fresh provider of the registered type, as FML builds it.
        dim = mcc$resolve(dim);
        Integer type;
        synchronized (DIMENSIONS) {
            type = DIMENSIONS.get(dim);
        }
        Class<?> cls = type == null ? null : providers.get(type);
        if (cls == null) return null;
        try {
            WorldProvider provider = (WorldProvider) Declared.constructor(cls).newInstance();
            provider.setDimension(dim);
            return provider;
        } catch (ReflectiveOperationException | RuntimeException | NoClassDefFoundError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Dimensions").warn("Could not create the provider {} for dimension {}", cls.getName(), dim, e);
            return null;
        }
    }

    public static File getCurrentSaveRootDirectory() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.getWorldPath(LevelResource.ROOT).normalize().toFile();
    }

    public static boolean shouldLoadSpawn(int dim) {
        int internal = mcc$resolve(dim);
        Integer type;
        synchronized (DIMENSIONS) {
            type = DIMENSIONS.get(internal);
        }
        return SPAWN_LOADED.getOrDefault(type == null ? internal : type, dim == 0);
    }
}
