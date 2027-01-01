package org.kylebeep.legacyconnector.v1_7_10.dimension;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mod dimensions. A dimension a legacy mod registers with {@code DimensionManager.registerDimension(id, type)}
 * becomes a modern dimension whose chunk generator ({@link LegacyChunkGenerator}) runs the mod's
 * {@code WorldProvider.createChunkGenerator()}, whose biomes come from the provider's chunk manager, and whose world
 * provider object is an instance of the mod's provider class. Its key is {@code <mod>:<name>} when {@code dimensions.names}
 * names it ({@link org.kylebeep.legacyconnector.core.NameMappings}: {@code lotr:middle_earth}), else
 * {@code legacyconnector:dim/<id>}. The key of older versions, {@code legacyconnector:dim_<id>}, stays an alias: the server
 * answers it with the dimension's level (commands, saved players and respawn points), and a world saved under it keeps its
 * folder ({@code MinecraftServerLevelAliasMixin}, {@code DimensionStorageFolderMixin}).
 */
public final class LegacyDimensions {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    private static final String NAMESPACE = "legacyconnector";
    /** The key of a dimension without a name: {@code legacyconnector:dim/<id>}. */
    private static final String PREFIX = "dim/";
    /** The key of older versions, still read: {@code legacyconnector:dim_<id>}. */
    private static final String OLD_PREFIX = "dim_";
    /** The dimension special effects every mod dimension names (registered on the client). */
    public static final ResourceLocation EFFECTS = ResourceLocation.fromNamespaceAndPath(NAMESPACE, "legacy_dimension");

    private LegacyDimensions() {}

    static {
        org.kylebeep.legacyconnector.core.FormerDimensionKeys.dimensionsOf(() -> DimensionManager.mcc$modDimensions().keySet().stream()
                .map(id -> new org.kylebeep.legacyconnector.core.FormerDimensionKeys.Dimension(id(id), formerKeys(id))).toList());
    }

    /** Keys decided so far (once the dimension's mod is known); and back. */
    private static final Map<Integer, ResourceLocation> KEYS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Integer> IDS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The level key's location of mod dimension {@code dimension}: its configured name, else the name its provider class suggests
     * ({@link #inferredName}), else {@code legacyconnector:dim/<id>}.
     */
    public static ResourceLocation id(int dimension) {
        ResourceLocation known = KEYS.get(dimension);
        if (known != null) return known;
        String owner = DimensionManager.mcc$owner(dimension);
        // a hidden id (the second mod of a shared id, DimensionIds): named and recorded by the id its mod registered
        int legacy = DimensionIds.DIMENSIONS.legacyOf(dimension);
        boolean hidden = legacy != dimension;
        ResourceLocation key = null;
        String mod = null, source = "derived";
        if (owner != null) {
            var record = org.kylebeep.legacyconnector.core.LegacyMods.byLegacyId(owner);
            // the mod's own NeoForge id: the separate one it gets when a modern mod already uses the name (witchery_legacy)
            String namespace = (record != null && record.container != null ? record.container.getModId() : owner).toLowerCase(java.util.Locale.ROOT);
            mod = namespace;
            String name = org.kylebeep.legacyconnector.core.NameMappings.name(
                    org.kylebeep.legacyconnector.core.NameMappings.Kind.DIMENSION, owner, record == null ? null : record.modernId, legacy);
            // in order: the configured name, the name of the provider class (WorldProviderPocketPlane -> pocket_plane; with the id when
            // the mod's provider class serves several dimensions), the id under the mod's namespace (a hidden id only)
            java.util.List<String[]> candidates = new java.util.ArrayList<>(4);
            if (name != null) candidates.add(new String[] {name, org.kylebeep.legacyconnector.core.NameMappings.source(
                    org.kylebeep.legacyconnector.core.NameMappings.Kind.DIMENSION, owner, record == null ? null : record.modernId, legacy)});
            String inferred = inferredName(DimensionManager.mcc$modDimensions().get(dimension));
            if (inferred != null) {
                // one of several made while the server runs: always with its id, whichever is asked for first (its type's own level has the plain name)
                if (!LATER.contains(dimension)) candidates.add(new String[] {inferred, "inferred"});
                candidates.add(new String[] {inferred + "_" + (legacy < 0 ? "m" + -legacy : Integer.toString(legacy)), "inferred"});
            }
            if (hidden) candidates.add(new String[] {PREFIX + legacy, "derived"});
            if (ResourceLocation.isValidNamespace(namespace)) {
                for (String[] c : candidates) {
                    if (!ResourceLocation.isValidPath(c[0])) continue;
                    ResourceLocation named = ResourceLocation.fromNamespaceAndPath(namespace, c[0]);
                    Integer taken = IDS.putIfAbsent(named, dimension);
                    if (taken == null || taken == dimension) {
                        key = named;
                        source = c[1];
                        break;
                    }
                    if (!"inferred".equals(c[1])) LOG.warn("Dimensions {} and {} are both named {}; {} gets another key", label(taken), legacy, named, legacy);
                }
            }
        }
        if (key == null) key = ResourceLocation.fromNamespaceAndPath(NAMESPACE, PREFIX + dimension);
        // decided for good only once the dimension is registered (its mod known); an early question gets the plain key, not kept
        if (owner != null || DimensionManager.mcc$registered(dimension)) {
            ResourceLocation previous = KEYS.putIfAbsent(dimension, key);
            if (previous != null) return previous;
            IDS.putIfAbsent(key, dimension);
            // the table of resolved names (config/legacyconnector/names.txt)
            org.kylebeep.legacyconnector.core.NameMappings.record(org.kylebeep.legacyconnector.core.NameMappings.Kind.DIMENSION,
                    mod != null ? mod : "?", legacy, key, source);
        }
        return key;
    }

    /** Dimensions registered after loading under another id than their provider type's: one type serves any number of them (ages, stations). */
    private static final java.util.Set<Integer> LATER = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** A mod registered dimension {@code id}: its key is decided anew, an earlier dimension of the id (another world's) may have been another mod's. */
    public static void registered(int id, int type) {
        // (a mod's own numbers: an id another mod holds too is a hidden one here, for the dimension and the type apart)
        if (DimensionIds.TYPES.legacyOf(type) != DimensionIds.DIMENSIONS.legacyOf(id) && org.kylebeep.legacyconnector.core.LegacyLifecycle.loadingDone()) LATER.add(id);
        else LATER.remove(id);
        ResourceLocation known = KEYS.remove(id);
        if (known != null) IDS.remove(known, id);
        MISSES.clear();
    }

    /**
     * The name a provider class suggests: the part after the last {@code WorldProvider} (before it when nothing follows), else the name without
     * {@code Provider}, as a resource path ({@code LOTRWorldProviderMiddleEarth} -> {@code middle_earth}, {@code BedrockWorldProvider} ->
     * {@code bedrock}); null for none or a vanilla-shaped name.
     */
    public static String inferredName(Class<?> provider) {
        if (provider == null || provider.getName().startsWith("legacyconnector.")) return null;
        String s = provider.getSimpleName();
        for (String marker : new String[] {"WorldProvider", "Provider"}) {
            int at = s.lastIndexOf(marker);
            if (at < 0) continue;
            String after = s.substring(at + marker.length());
            s = after.isEmpty() ? s.substring(0, at) : after;
            break;
        }
        String path = org.kylebeep.legacyconnector.core.NameMappings.readablePath(s, null);
        if (path == null || path.equals("overworld") || path.equals("the_nether") || path.equals("the_end") || path.startsWith("dim/")) return null;
        return path;
    }

    /** A mod dimension for log lines: its level key and id ({@code lotr:middle_earth (100)}) once decided, else the id. */
    public static String label(int dimension) {
        ResourceLocation key = KEYS.get(dimension);
        return key == null ? Integer.toString(dimension) : key + " (" + dimension + ")";
    }

    public static ResourceKey<Level> levelKey(int dimension) {
        return ResourceKey.create(Registries.DIMENSION, id(dimension));
    }

    /**
     * The legacy dimension id of a mod dimension's key: {@code legacyconnector:dim/<id>}, the older {@code legacyconnector:dim_<id>} or a
     * configured name ({@code lotr:middle_earth}); null for any other location.
     */
    public static Integer idOf(ResourceLocation location) {
        Integer plain = plainIdOf(location);
        // a plain key answers only for a dimension that has no name: a named one (configured or inferred) is not known by its number
        if (plain != null) return plainKey(plain) ? plain : null;
        Integer named = IDS.get(location);
        if (named != null) return named;
        if (NAMESPACE.equals(location.getNamespace()) || "minecraft".equals(location.getNamespace())) return null;
        // a modern mod's dimension, asked per frame on the client: answered from the misses until another key is decided
        int decided = KEYS.size();
        Integer missedAt = MISSES.get(location);
        if (missedAt != null && missedAt == decided) return null;
        // a name asked before its key was decided: decide the keys of the registered dimensions
        for (int id : DimensionManager.mcc$modDimensions().keySet()) id(id);
        Integer found = IDS.get(location);
        if (found == null) MISSES.put(location, KEYS.size());
        return found;
    }

    private static final Map<ResourceLocation, Integer> MISSES = new java.util.concurrent.ConcurrentHashMap<>();

    /** True when dimension {@code id} has no name, so its key is {@code legacyconnector:dim/<id>} (and {@code dim_<id>} an alias of it). */
    private static boolean plainKey(int id) {
        return NAMESPACE.equals(id(id).getNamespace());
    }

    /** The id in {@code legacyconnector:dim/<id>} or {@code legacyconnector:dim_<id>}, else null. */
    private static Integer plainIdOf(ResourceLocation location) {
        if (!NAMESPACE.equals(location.getNamespace())) return null;
        String path = location.getPath();
        String number = path.startsWith(PREFIX) ? path.substring(PREFIX.length()) : path.startsWith(OLD_PREFIX) ? path.substring(OLD_PREFIX.length()) : null;
        if (number == null) return null;
        try {
            return Integer.parseInt(number);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * The current key of a mod dimension asked for by another of its keys ({@code legacyconnector:dim_<id>} of older versions, or
     * {@code legacyconnector:dim/<id>} of a dimension that now has a name), else null.
     */
    public static ResourceKey<Level> alias(ResourceKey<Level> key) {
        if (key == null) return null;
        Integer id = plainIdOf(key.location());
        if (id == null && !"minecraft".equals(key.location().getNamespace()) && !IDS.containsKey(key.location())) {
            ResourceLocation now = org.kylebeep.legacyconnector.core.FormerDimensionKeys.now(key.location());
            id = now == null ? null : IDS.get(now);
        }
        // a named dimension's old plain key is an alias too (a world saved before the dimension had a name); unknown ids give null
        if (id == null || !DimensionManager.mcc$registered(id)) return null;
        ResourceKey<Level> current = levelKey(id);
        return current.location().equals(key.location()) ? null : current;
    }

    /**
     * The storage folders a mod dimension's chunks may already be in, for a world saved by another version or with other names: the
     * folders of {@code legacyconnector:dim_<id>}, {@code legacyconnector:dim/<id>} and the configured name, other than {@code current}.
     */
    public static java.util.List<ResourceLocation> otherKeys(ResourceLocation current) {
        Integer id = idOf(current);
        if (id == null || DimensionIds.DIMENSIONS.legacyOf(id) != id) return java.util.List.of();
        // the folders only: a world saved under the number before the dimension had a name keeps its chunks (no key alias, see idOf)
        java.util.List<ResourceLocation> out = new java.util.ArrayList<>(3);
        for (ResourceLocation k : new ResourceLocation[] {ResourceLocation.fromNamespaceAndPath(NAMESPACE, OLD_PREFIX + id),
                ResourceLocation.fromNamespaceAndPath(NAMESPACE, PREFIX + id), id(id)}) {
            if (!k.equals(current) && !out.contains(k)) out.add(k);
        }
        return out;
    }

    private static java.util.List<ResourceLocation> formerKeys(int id) {
        Class<?> provider = DimensionManager.mcc$modDimensions().get(id);
        return org.kylebeep.legacyconnector.core.FormerDimensionKeys.of(provider, DimensionIds.DIMENSIONS.legacyOf(id), id(id), IDS::containsKey, inferredName(provider));
    }

    /** The level a legacy generator of {@code dimension} makes: the game's own for 0, -1 and 1 (a mod replaced their provider), else the mod dimension's. */
    static ResourceKey<Level> generatedKey(int dimension) {
        return dimension == 0 ? Level.OVERWORLD : dimension == -1 ? Level.NETHER : dimension == 1 ? Level.END : levelKey(dimension);
    }

    /** The level a number stands for, whoever made it: the game's own, a loaded one of today's mods, else a mod dimension of 1.7.10. */
    public static ResourceKey<Level> anyLevelKey(int dimension) {
        var server = dimension >= -1 && dimension <= 1 ? null : net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        var loaded = server == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.DimensionBridge.loaded(server, dimension);
        return loaded == null ? generatedKey(dimension) : loaded.dimension();
    }

    /** The provider of a mod dimension's level (null before the level exists). */
    public static WorldProvider provider(int dimension) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        // dimension 0: the overworld of a world created with a mod's world type that has its own chunk generator (LegacyWorldPresets);
        // dimensions 1 and -1: the End and the Nether of a mod that replaced their provider (ReplacedEnd, ReplacedNether)
        var level = dimension == 0 ? server.overworld() : org.kylebeep.legacyconnector.core.LevelUnloads.loaded(server, generatedKey(dimension));
        return provider(level, dimension);
    }

    /**
     * The provider of one level of dimension {@code dimension} (null if the level is null or the provider cannot be built). A save can load
     * two levels of one id (the named key and the old {@code legacyconnector:dim_<id>}): each has its own provider, and a generator asks
     * for its own level's (LegacyChunkGenerator.bind).
     */
    public static WorldProvider provider(net.minecraft.server.level.ServerLevel level, int dimension) {
        if (level == null) return null;
        if (BROKEN.contains(dimension)) return null;
        try {
            var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
            WorldProvider provider = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$provider(world);
            return world.mcc$providerFailed && placeholderId(dimension) ? null : provider;
        } catch (RuntimeException | LinkageError e) {
            // a mod's provider that cannot be built must not take the server down: the dimension generates with the fallback provider's defaults
            if (BROKEN.add(dimension)) LOG.error("The world provider of dimension {} cannot be created; using defaults", label(dimension), e);
            return null;
        }
    }

    /**
     * Whether {@code dimension} is only a provider TYPE's id that no mod registered as a dimension. Such a type gets a level under its own id
     * ({@link DimensionManager#mcc$modDimensions}), because some mods (Galacticraft) register the dimension of that id when the server starts,
     * after the dimension data is written. For the others (Mystcraft: the dimensions are its ages, registered with ids of their own when they
     * are made) that level is a placeholder 1.7.10 did not have: no mod sends anyone there. It is one for as long as nobody registers a dimension
     * of that very id, also while the type has dimensions of other ids.
     */
    public static boolean placeholderId(int dimension) {
        return DimensionManager.mcc$typeWithoutDimension(dimension) != null;
    }

    /**
     * Asked when a mod's provider threw while it was attached to its world. True for a placeholder: its provider cannot exist without a real
     * dimension's data, which is not an error and must not be thrown into whoever looks at the world (every world generator of every mod did).
     */
    public static boolean placeholderFailed(int dimension, Throwable why) {
        if (!placeholderId(dimension)) return false;
        if (PLACEHOLDERS.add(dimension)) {
            LOG.info("Dimension {} is a provider type without a dimension of its own ({}); its placeholder level stays empty", label(dimension), why.toString());
        }
        return true;
    }

    /** Whether the level is a placeholder ({@link #placeholderId}) whose provider cannot be built: mods must not see it at all. */
    public static boolean emptyPlaceholder(net.minecraft.server.level.ServerLevel level) {
        Integer id = idOf(level.dimension().location());
        if (id == null || !placeholderId(id)) return false;
        try {
            var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$provider(world);
            return world.mcc$providerFailed;
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    private static final java.util.Set<Integer> BROKEN = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Set<Integer> PLACEHOLDERS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static {
        // another world has other levels, and other data for the same id: its provider gets a try of its own
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            BROKEN.clear();
            PLACEHOLDERS.clear();
        });
    }

    /** The provider object of a level: the mod's class for mod dimensions, the game's own class otherwise. */
    public static WorldProvider newProvider(Level level) {
        Integer id = idOf(level.dimension().location());
        // a level that exists under a named dimension's old plain key (a save loading both keys) is that dimension: idOf does not know a
        // named dimension by its number, but the level must get the mod's provider, not the plain one (its terrain came out as the overworld's)
        if (id == null) {
            Integer plain = plainIdOf(level.dimension().location());
            if (plain != null && DimensionManager.mcc$registered(plain)) id = plain;
        }
        if (id == null && level.dimension() == Level.END && ReplacedEnd.provider() != null) id = 1;
        if (id == null && level.dimension() == Level.OVERWORLD && ReplacedOverworld.provider() != null) id = 0;
        if (id == null && level.dimension() == Level.NETHER && ReplacedNether.provider() != null) id = -1;
        if (id != null) {
            Class<?> cls = id == 1 ? ReplacedEnd.provider() : id == 0 ? ReplacedOverworld.provider() : id == -1 ? ReplacedNether.provider()
                    : DimensionManager.mcc$modDimensions().get(id);
            if (cls == null) cls = DimensionManager.mcc$typeWithoutDimension(id); // a placeholder that is asked for after the type's first dimension
            if (cls != null && !(PLACEHOLDERS.contains(id) && placeholderId(id))) {
                try {
                    var ctor = Declared.constructor(cls);
                    ctor.setAccessible(true);
                    WorldProvider p = (WorldProvider) ctor.newInstance();
                    p.setDimension(id);
                    return p;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    if (!placeholderFailed(id, e)) LOG.error("Could not create the world provider {} of dimension {}", cls.getName(), id, e);
                }
            }
        }
        return WorldProvider.mcc$forLevel(level.dimension(), level.dimensionType().hasSkyLight(), level.dimensionType().ultraWarm());
    }

    /** The dimension type of a mod dimension: 1.7.10's 0-255 world with the provider's sky and ambient light. */
    static JsonObject dimensionType(boolean sky, float ambient) {
        return dimensionType(sky, ambient, true);
    }

    /** {@code bedWorks}: the provider's {@code canRespawnHere} (a bed where players cannot respawn explodes, as 1.7.10's did). */
    static JsonObject dimensionType(boolean sky, float ambient, boolean bedWorks) {
        JsonObject type = new JsonObject();
        type.addProperty("ultrawarm", false);
        type.addProperty("natural", true);
        type.addProperty("coordinate_scale", 1.0);
        type.addProperty("has_skylight", sky);
        type.addProperty("has_ceiling", false);
        type.addProperty("ambient_light", ambient);
        type.addProperty("monster_spawn_light_level", 7);
        type.addProperty("monster_spawn_block_light_limit", 0);
        type.addProperty("piglin_safe", false);
        type.addProperty("bed_works", bedWorks);
        type.addProperty("respawn_anchor_works", false);
        type.addProperty("has_raids", false);
        type.addProperty("logical_height", 256);
        type.addProperty("min_y", 0);
        type.addProperty("height", 256);
        type.addProperty("infiniburn", "#minecraft:infiniburn_overworld");
        type.addProperty("effects", EFFECTS.toString()); // client: LegacyDimensionEffects asks the provider
        return type;
    }

    /** Sky flag and ambient light read from one provider instance per dimension (constructing a provider may create the mod's biomes). */
    private static final Map<Integer, float[]> PROVIDER_PROPS = new java.util.HashMap<>();

    /**
     * Constructs every registered mod provider once. Providers create biomes in their constructors (OreSpawn's dimensions make Chaos, Utopia,
     * Villages...), so this runs before the biome data is written: otherwise the dimension's biome list names biomes that have no generated
     * definition and the dimension registry fails to load (world creation screen).
     */
    public static synchronized void warmProviders() {
        for (var e : DimensionManager.mcc$modDimensions().entrySet()) {
            if (PROVIDER_PROPS.containsKey(e.getKey())) continue;
            float sky = 1.0F;
            float ambient = 0.0F;
            float respawn = 1.0F;
            try {
                var ctor = Declared.constructor(e.getValue());
                ctor.setAccessible(true);
                WorldProvider p = (WorldProvider) ctor.newInstance();
                sky = p.hasNoSky ? 0.0F : 1.0F;
                ambient = p.mcc$ambientLight();
                respawn = org.kylebeep.legacyconnector.core.worldgen.WorldlessAnswers.yes(p::canRespawnHere) ? 1.0F : 0.0F;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                // the overworld-like defaults stay, and the dimension (a save may hold its chunks); newProvider asks again when the world opens
                Throwable cause = ex instanceof java.lang.reflect.InvocationTargetException && ex.getCause() != null ? ex.getCause() : ex;
                LOG.warn("{}: its world provider {} of dimension {} cannot be made while the game loads ({}): the dimension gets the overworld's sky and light",
                        org.kylebeep.legacyconnector.core.degraded.Ledgers.ownerOf(e.getValue(), cause), e.getValue().getName(), e.getKey(), cause.toString(), cause);
            }
            PROVIDER_PROPS.put(e.getKey(), new float[] {sky, ambient, respawn});
        }
    }

    /** Dimension types and dimensions of every mod dimension registered by the end of legacy loading. */
    public static void contribute(Map<String, Supplier<byte[]>> out) {
        RuntimeDimensions.contribute(out);
        ReplacedEnd.contribute(out);
        warmProviders();
        org.kylebeep.legacyconnector.core.LoadSteps.each(DimensionManager.mcc$modDimensions().entrySet(), "the dimension", Map.Entry::getValue, e -> contribute(e, out));
    }

    private static void contribute(Map.Entry<Integer, Class<?>> e, Map<String, Supplier<byte[]>> out) {
        int id = e.getKey();
        float[] props = PROVIDER_PROPS.get(id);
        boolean sky = props[0] > 0.5F;
        float ambient = props[1];
        JsonObject type = dimensionType(sky, ambient, props[2] > 0.5F);
        byte[] typeBytes = type.toString().getBytes(StandardCharsets.UTF_8);
        ResourceLocation key = id(id);
        out.put("data/" + key.getNamespace() + "/dimension_type/" + key.getPath() + ".json", () -> typeBytes);

        JsonObject biomeSource = new JsonObject();
        biomeSource.addProperty("type", NAMESPACE + ":legacy");
        biomeSource.addProperty("dimension", id);
        JsonArray biomes = new JsonArray();
        LegacyBiomeSource.allBiomeIds().forEach(biomes::add);
        biomeSource.add("biomes", biomes);
        JsonObject generator = new JsonObject();
        generator.addProperty("type", NAMESPACE + ":legacy");
        generator.addProperty("dimension", id);
        generator.add("biome_source", biomeSource);
        JsonObject stem = new JsonObject();
        stem.addProperty("type", key.toString());
        stem.add("generator", generator);
        byte[] stemBytes = stem.toString().getBytes(StandardCharsets.UTF_8);
        out.put("data/" + key.getNamespace() + "/dimension/" + key.getPath() + ".json", () -> stemBytes);
        int legacy = DimensionIds.DIMENSIONS.legacyOf(id);
        LOG.info("Mod dimension {} ({}) is available as {}", legacy, e.getValue().getName(), key);
    }
}
