package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.Arrays;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.storage.LevelData;
import org.kylebeep.legacyconnector.v1_15_2.world.WorldTypes1152;

/**
 * Minecraft 1.15's {@code LevelType} (MCP {@code WorldType}): the world type a world was made with. 1.16 dropped it (the generator settings say it);
 * {@link #of(Level)} answers the type whose generator the overworld runs. A mod's own type is a world preset, its generator the one the type makes
 * ({@link WorldTypes1152}).
 */
public class LegacyLevelType1152 {
    public static LegacyLevelType1152[] LEVEL_TYPES = new LegacyLevelType1152[16];
    public static final LegacyLevelType1152 NORMAL = new LegacyLevelType1152(0, "default", "default", 1).setHasReplacement();
    public static final LegacyLevelType1152 FLAT = new LegacyLevelType1152(1, "flat", "flat", 0).setCustomOptions(true);
    public static final LegacyLevelType1152 LARGE_BIOMES = new LegacyLevelType1152(2, "largeBiomes", "largeBiomes", 0);
    public static final LegacyLevelType1152 AMPLIFIED = new LegacyLevelType1152(3, "amplified", "amplified", 0).setHasHelpText();
    public static final LegacyLevelType1152 CUSTOMIZED = new LegacyLevelType1152(4, "customized", "normal", 0).setCustomOptions(true).setSelectableByUser(false);
    public static final LegacyLevelType1152 BUFFET = new LegacyLevelType1152(5, "buffet", "buffet", 0).setCustomOptions(true);
    public static final LegacyLevelType1152 DEBUG_ALL_BLOCK_STATES = new LegacyLevelType1152(6, "debug_all_block_states", "debug_all_block_states", 0);
    public static final LegacyLevelType1152 NORMAL_1_1 = new LegacyLevelType1152(8, "default_1_1", "default_1_1", 0).setSelectableByUser(false);

    private final int id;
    private final String generatorName;
    private final String generatorSerialization;
    private final int version;
    private boolean selectable = true;
    private boolean replacement;
    private boolean hasHelpText;
    private boolean hasCustomOptions;

    /** Forge 31's constructor for a mod's type: the next free id. */
    public LegacyLevelType1152(String name) {
        this(nextId(), name, name, 0);
        String owner = net.neoforged.fml.ModLoadingContext.get().getActiveNamespace();
        WorldTypes1152.offer(this, owner == null || owner.equals("minecraft") ? null : owner);
    }

    private LegacyLevelType1152(int id, String name, String serialization, int version) {
        this.id = id;
        this.generatorName = name;
        this.generatorSerialization = serialization;
        this.version = version;
        synchronized (LegacyLevelType1152.class) {
            LEVEL_TYPES[id] = this;
        }
    }

    private static synchronized int nextId() {
        // 0 to 8 are the game's (7 was never used)
        for (int i = 9; i < LEVEL_TYPES.length; i++) if (LEVEL_TYPES[i] == null) return i;
        int next = LEVEL_TYPES.length;
        LEVEL_TYPES = Arrays.copyOf(LEVEL_TYPES, next + 16);
        return next;
    }

    /** The type of the world {@code level} belongs to; on a client what its server calls it, as the join packet did. */
    public static LegacyLevelType1152 of(Level level) {
        if (level == null) return NORMAL;
        if (level.isClientSide) {
            String name = org.kylebeep.legacyconnector.core.worldgen.ToldWorldType.name("1.15.2", level);
            LegacyLevelType1152 told = name == null ? null : getLevelType(name);
            return told != null ? told : name == null && org.kylebeep.legacyconnector.core.worldgen.ToldWorldType.flat(level) ? FLAT : NORMAL;
        }
        if (WorldTypes1152.making() != null) return WorldTypes1152.making();
        var overworld = level.getServer() == null ? null : level.getServer().overworld();
        return overworld == null ? NORMAL : of(overworld.getChunkSource().getGenerator());
    }

    /** 1.15's {@code worldInfo.getGenerator()}: the level data no longer holds it, the running server's overworld answers. */
    public static LegacyLevelType1152 of(LevelData data) {
        if (WorldTypes1152.making() != null) return WorldTypes1152.making();
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null && data != null && data.getClass().getName().endsWith("ClientLevelData")) return ClientOnly.now();
        return server == null || server.overworld() == null ? NORMAL : of(server.overworld().getChunkSource().getGenerator());
    }

    private static LegacyLevelType1152 of(ChunkGenerator generator) {
        LegacyLevelType1152 ofMod = WorldTypes1152.of(generator);
        if (ofMod != null) return ofMod;
        if (generator instanceof net.minecraft.world.level.levelgen.FlatLevelSource) return FLAT;
        if (generator instanceof net.minecraft.world.level.levelgen.DebugLevelSource) return DEBUG_ALL_BLOCK_STATES;
        if (generator instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator noise) {
            if (noise.stable(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.AMPLIFIED)) return AMPLIFIED;
            if (noise.stable(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.LARGE_BIOMES)) return LARGE_BIOMES;
        }
        return NORMAL;
    }

    /** Client classes, loaded on a client only. */
    private static final class ClientOnly {
        /** The type of the level the player is in. */
        static LegacyLevelType1152 now() {
            return of(net.minecraft.client.Minecraft.getInstance().level);
        }
    }

    public String getName() {
        return generatorName;
    }

    public String getSerialization() {
        return generatorSerialization;
    }

    public String getDescriptionId() {
        return "generator." + generatorName;
    }

    public String getHelpTextId() {
        return getDescriptionId() + ".info";
    }

    public int getVersion() {
        return version;
    }

    public LegacyLevelType1152 getReplacementForVersion(int savedVersion) {
        return this == NORMAL && savedVersion == 0 ? NORMAL_1_1 : this;
    }

    public boolean hasCustomOptions() {
        return hasCustomOptions;
    }

    public LegacyLevelType1152 setCustomOptions(boolean custom) {
        this.hasCustomOptions = custom;
        return this;
    }

    public LegacyLevelType1152 setSelectableByUser(boolean selectable) {
        this.selectable = selectable;
        return this;
    }

    public boolean isSelectable() {
        return selectable;
    }

    private LegacyLevelType1152 setHasReplacement() {
        this.replacement = true;
        return this;
    }

    public boolean hasReplacement() {
        return replacement;
    }

    public static LegacyLevelType1152 getLevelType(String name) {
        for (LegacyLevelType1152 type : LEVEL_TYPES) if (type != null && type.generatorName.equalsIgnoreCase(name)) return type;
        return null;
    }

    public int getId() {
        return id;
    }

    public boolean hasHelpText() {
        return hasHelpText;
    }

    public LegacyLevelType1152 setHasHelpText() {
        this.hasHelpText = true;
        return this;
    }

    /**
     * Forge 31's hook a mod's type overrides; the vanilla types' generators are the host's. Null while a type is asked for a level's generator: the game's
     * own is taken then. A level that is there already has the generator that is being made, which must not become its own delegate.
     */
    public ChunkGenerator createChunkGenerator(Level level) {
        if (org.kylebeep.legacyconnector.v1_15_2.world.WorldTypes1152.making() != null) return null;
        return level instanceof net.minecraft.server.level.ServerLevel s && s.getChunkSource() != null ? s.getChunkSource().getGenerator() : null;
    }

    /** Forge 31's hook for the height of the clouds. */
    public float getCloudHeight() {
        return 128.0F;
    }

    /** Forge 31's hook for how fast the fog darkens towards the bottom of the world. */
    public double voidFadeMagnitude() {
        return this == FLAT ? 1.0D : 0.03125D;
    }

    /** Forge 31's hook for the horizon; its dimensions did not ask it. */
    public double getHorizon(Level level) {
        return this == FLAT ? 0.0D : 63.0D;
    }

    /** What a mod's type of the client's world says to one of the two in the game's own dimensions; {@code current} where it has no answer of its own. */
    public static float look(Level level, String method, float current) {
        if (level == null || Float.isNaN(current) || level.dimension() != Level.OVERWORLD && level.dimension() != Level.NETHER && level.dimension() != Level.END) return current;
        return of(level).look(method, current);
    }

    float look(String method, float current) {
        if (getClass() == LegacyLevelType1152.class) return current;
        try {
            if (org.kylebeep.legacyconnector.util.Declared.publicOwner(getClass(), method) == LegacyLevelType1152.class) return current;
            return method.equals("getCloudHeight") ? getCloudHeight() : (float) voidFadeMagnitude();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return current;
        }
    }

    /** What a mod wrote into {@code DedicatedServerProperties.levelType}. */
    private static final java.util.Map<Object, LegacyLevelType1152> WRITTEN = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code serverProperties.levelType}: the type the file's {@code level-type} names, the normal one when it is none of the game's or a mod's. */
    public static LegacyLevelType1152 ofProperties(net.minecraft.server.dedicated.DedicatedServerProperties properties) {
        LegacyLevelType1152 written = WRITTEN.get(properties);
        if (written != null) return written;
        java.util.Properties file = net.neoforged.fml.util.ObfuscationReflectionHelper.getPrivateValue(net.minecraft.server.dedicated.Settings.class,
                properties, "properties");
        String name = file == null ? "" : file.getProperty("level-type", "").trim();
        if (name.startsWith("minecraft:")) name = name.substring("minecraft:".length());
        LegacyLevelType1152 type = getLevelType(name.replace("_", ""));   // large_biomes was largeBiomes
        if (type == null) type = getLevelType(name);
        return type == null ? NORMAL : type;
    }

    private static volatile LegacyLevelType1152 written;

    /** The type a mod wrote last ({@link #setOfProperties}), or null. */
    public static LegacyLevelType1152 written() {
        return written;
    }

    /** Remembered for the next read, and for the world a server makes ({@link WorldTypes1152#levelType}). */
    public static void setOfProperties(net.minecraft.server.dedicated.DedicatedServerProperties properties, LegacyLevelType1152 type) {
        WRITTEN.put(properties, type == null ? NORMAL : type);
        written = type;
    }
}
