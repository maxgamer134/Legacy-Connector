package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Minecraft 1.15.2's {@code DimensionType} (forward stage A0, {@code forward/1.15.2/mc-classes.tsv} renames the class to this one). In 1.15 a dimension
 * type was the identity of a dimension: an object per world with a numeric id ({@code OVERWORLD} 0, {@code NETHER} -1, {@code THE_END} 1), compared with
 * {@code ==}, handed to {@code MinecraftServer.getLevel(type)}. 1.16 split it into the data-driven {@code DimensionType} (sky light, ceiling, ...) and the
 * level key {@code ResourceKey<Level>}; this class is the level key with the 1.15 face. One instance per key ({@link #of}), so {@code ==} still works.
 * The numbers of the others belong to the open world ({@link DimensionNumbers1152}), as Forge kept them; mods hold the objects from one world to the next.
 */
public class LegacyDimensionType1152 {
    private static final Map<ResourceKey<Level>, LegacyDimensionType1152> BY_KEY = new ConcurrentHashMap<>();

    // vanilla's own keys by name (ResourceKey.create answers one object per name), so this class's initialiser does not load Level (HelperStaticInitTest)
    public static final LegacyDimensionType1152 OVERWORLD = register(vanilla("overworld"), 0, "");
    public static final LegacyDimensionType1152 NETHER = register(vanilla("the_nether"), -1, "_nether");
    public static final LegacyDimensionType1152 THE_END = register(vanilla("the_end"), 1, "_end");

    /**
     * What makes the {@code Dimension} of a level of this type: {@code (level, type) -> dimension}. The game's until a mod puts its own here (1.14 and
     * 1.15 mods open the field with an access transformer). A mod dimension is made by whatever stands here, and the end takes its biomes from what a mod put
     * here. The overworld and the nether stay 1.21.1's data-driven ones: a mod's factory for them is kept and can be read back ({@code ModDimensions1152} logs it).
     */
    @SuppressWarnings("rawtypes")
    public volatile java.util.function.BiFunction factory = new OwnFactory();

    private final ResourceKey<Level> key;
    /** Of the game's three; null: the open world numbers it. */
    private final Integer id;
    private final String fileSuffix;
    private volatile org.kylebeep.legacyconnector.v1_15_2.world.LegacyModDimension1152 modType;
    private volatile net.minecraft.network.FriendlyByteBuf data;
    private volatile boolean modSkyLight = true;
    /** The dimensions mods registered, in their order. */
    private static final Map<ResourceLocation, LegacyDimensionType1152> OF_MODS = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>());

    protected LegacyDimensionType1152(ResourceKey<Level> key, Integer id, String fileSuffix) {
        this.key = key;
        this.id = id;
        this.fileSuffix = fileSuffix;
    }

    /**
     * 1.15's own constructor, for a type a mod makes for a world of its own making (a level that is only drawn, as an elevator's cabin): no registry knows
     * it, {@link #of} never answers it.
     */
    @SuppressWarnings("rawtypes")
    protected LegacyDimensionType1152(int id, String fileSuffix, String folder, java.util.function.BiFunction factory, boolean hasSkyLight,
            org.kylebeep.legacyconnector.v1_17_1.world.BiomeZoomer1171 zoomer, org.kylebeep.legacyconnector.v1_15_2.world.LegacyModDimension1152 modType,
            net.minecraft.network.FriendlyByteBuf data) {
        this.key = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("legacyconnector", "detached/" + id));
        this.id = id;
        this.fileSuffix = fileSuffix;
        this.factory = factory;
        this.modSkyLight = hasSkyLight;
        this.modType = modType;
        this.data = data;
    }

    private static ResourceKey<Level> vanilla(String name) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.withDefaultNamespace(name));
    }

    private static LegacyDimensionType1152 register(ResourceKey<Level> key, Integer id, String suffix) {
        LegacyDimensionType1152 t = new LegacyDimensionType1152(key, id, suffix);
        BY_KEY.put(key, t);
        return t;
    }

    /** The 1.15 dimension type of a level key (one object per key). */
    public static LegacyDimensionType1152 of(ResourceKey<Level> key) {
        if (key == null) return null;
        LegacyDimensionType1152 t = BY_KEY.get(key);
        if (t != null) return t;
        synchronized (BY_KEY) {
            t = BY_KEY.get(key);
            if (t == null) t = register(key, null, "_" + key.location().getPath());
            return t;
        }
    }

    /** The dimension type of a level (null for null). */
    public static LegacyDimensionType1152 of(Level level) {
        return level == null ? null : of(level.dimension());
    }

    /** The level key this type stands for (helpers of this package hand it to the 1.21.1 API). */
    public ResourceKey<Level> key() {
        return key;
    }

    public int getId() {
        return id != null ? id : DimensionNumbers1152.number(key.location());
    }

    public String getFileSuffix() {
        return fileSuffix;
    }

    /** 1.15: the folder of the dimension under the world folder ({@code DIM-1}, {@code DIM1}, a mod's folder). */
    public File getStorageFolder(File world) {
        if (world == null) { // a client's save handler has no folder: null stays null, and a dimension's own folder is relative, as java.io.File makes it
            return key == net.minecraft.world.level.Level.OVERWORLD ? null
                    : net.minecraft.world.level.dimension.DimensionType.getStorageFolder(key, java.nio.file.Path.of("")).toFile();
        }
        return net.minecraft.world.level.dimension.DimensionType.getStorageFolder(key, world.toPath()).toFile();
    }

    /** 1.15's sky light flag: the level's dimension type when the level exists, else what the three vanilla dimensions had. */
    public boolean hasSkyLight() {
        if (modType != null) return modSkyLight;
        ServerLevel l = level();
        if (l != null) return l.dimensionType().hasSkyLight();
        return this != NETHER && this != THE_END;
    }

    /** Forge 1.15: the registry name of the type (the dimension's id). */
    public ResourceLocation getRegistryName() {
        return key.location();
    }

    /** Forge 1.15: true for the three vanilla dimensions. */
    public boolean isVanilla() {
        return this == OVERWORLD || this == NETHER || this == THE_END;
    }

    /** Forge 1.15: the {@code ModDimension} of a type a mod registered, else null. */
    public org.kylebeep.legacyconnector.v1_15_2.world.LegacyModDimension1152 getModType() {
        return modType;
    }

    /** Forge 1.15: the data the mod registered the dimension with. */
    public net.minecraft.network.FriendlyByteBuf getData() {
        return data;
    }

    /** Forge 1.15's {@code DimensionManager.registerDimension}: the type of {@code name}, made by {@code dimension}. */
    public static LegacyDimensionType1152 registerMod(ResourceLocation name, org.kylebeep.legacyconnector.v1_15_2.world.LegacyModDimension1152 dimension,
            net.minecraft.network.FriendlyByteBuf data, boolean hasSkyLight) {
        LegacyDimensionType1152 type = of(ResourceKey.create(Registries.DIMENSION, name));
        if (type.isVanilla()) throw new IllegalArgumentException("Dimension " + name + " is the game's");
        type.data = data;
        type.modSkyLight = hasSkyLight;
        type.modType = dimension;
        OF_MODS.put(name, type);
        return type;
    }

    /** The dimension this type's {@link #factory} makes for {@code level} (null while a mod dimension's type is asked for before its level exists). */
    @SuppressWarnings("unchecked")
    public LegacyDimension1152 make(Level level) {
        return (LegacyDimension1152) factory.apply(level, this);
    }

    /** 1.15's own name of {@link #make}. */
    public LegacyDimension1152 create(Level level) {
        return make(level);
    }

    /** Whether a mod replaced the {@link #factory}. */
    public boolean factoryReplaced() {
        return !(factory instanceof OwnFactory);
    }

    /** The factory a type starts with: the {@code ModDimension}'s for a mod's type, else the level's 1.15 view. Untyped: this class's initialiser makes three. */
    private static final class OwnFactory implements java.util.function.BiFunction<Object, Object, Object> {
        @Override
        public Object apply(Object level, Object type) {
            org.kylebeep.legacyconnector.v1_15_2.world.LegacyModDimension1152 mod = ((LegacyDimensionType1152) type).modType;
            if (mod != null) return mod.getFactory().apply((Level) level, (LegacyDimensionType1152) type);
            return level == null ? null : LegacyDimension1152.viewOf((Level) level);
        }
    }

    public static boolean anyOfMods() {
        return !OF_MODS.isEmpty();
    }

    public static Map<ResourceLocation, LegacyDimensionType1152> ofMods() {
        synchronized (OF_MODS) {
            return new java.util.LinkedHashMap<>(OF_MODS);
        }
    }

    /** The server level of this type, or null without a running server or when the server has no such level. */
    public ServerLevel level() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.getLevel(key);
    }

    public static LegacyDimensionType1152 getById(int id) {
        if (id == 0) return OVERWORLD;
        if (id == -1) return NETHER;
        if (id == 1) return THE_END;
        ResourceLocation name = DimensionNumbers1152.name(id);
        if (name == null) { // asked before the level was seen
            for (LegacyDimensionType1152 each : getAllTypes()) if (each.getId() == id) return each;
            return null;
        }
        LegacyDimensionType1152 type = of(ResourceKey.create(Registries.DIMENSION, name));
        // the number of a mod that is missing now is nobody's
        if (type.modType != null || DimensionNumbers1152.ofServer(name) || type.level() != null) return type;
        java.util.Set<ResourceLocation> there = DimensionNumbers1152.levels.get();
        return there == null || there.contains(name) ? type : null;
    }

    /** 1.15: the registered type of that name, or null. Vanilla's three answer always; another one when the server has the level. */
    public static LegacyDimensionType1152 getByName(ResourceLocation name) {
        if (name == null) return null;
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, name);
        LegacyDimensionType1152 t = BY_KEY.get(key);
        if (t != null) return t;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.getLevel(key) != null) return of(key);
        return null;
    }

    public static ResourceLocation getName(LegacyDimensionType1152 type) {
        return type == null ? null : type.key.location();
    }

    /** 1.15: every registered type (here: the server's levels, or the vanilla three without a server). */
    public static Iterable<LegacyDimensionType1152> getAllTypes() {
        List<LegacyDimensionType1152> out = new ArrayList<>();
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            out.addAll(List.of(OVERWORLD, NETHER, THE_END));
            out.addAll(ofMods().values());
            return out;
        }
        for (ServerLevel l : server.getAllLevels()) out.add(of(l.dimension()));
        return out;
    }

    @Override
    public String toString() {
        return key.location().toString();
    }
}
