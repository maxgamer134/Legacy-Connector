package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.Arrays;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.storage.LevelData;

/**
 * Minecraft 1.15's {@code LevelType} (MCP {@code WorldType}): the world type a world was made with. 1.16 dropped it (the generator settings say it);
 * {@link #of(Level)} answers the vanilla type whose generator the overworld runs. A mod's own type is an entry of the list its code can look up, but the
 * create-world screen does not offer it and no world is made with it.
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

    /** The type of the world {@code level} belongs to. A client knows only whether the world is flat, as the server tells it no more. */
    public static LegacyLevelType1152 of(Level level) {
        if (level == null) return NORMAL;
        if (level.isClientSide()) return level.getLevelData().getClass().getName().endsWith("ClientLevelData") && ClientOnly.flat(level) ? FLAT : NORMAL;
        return level.getServer() == null ? NORMAL : of(level.getServer().overworld().getChunkSource().getGenerator());
    }

    /** 1.15's {@code worldInfo.getGenerator()}: the level data no longer holds it, the running server's overworld answers. */
    public static LegacyLevelType1152 of(LevelData data) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null || server.overworld() == null ? NORMAL : of(server.overworld().getChunkSource().getGenerator());
    }

    private static LegacyLevelType1152 of(ChunkGenerator generator) {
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
        static boolean flat(Level level) {
            // the horizon of a flat world is its floor
            return level instanceof net.minecraft.client.multiplayer.ClientLevel c && c.getLevelData().getHorizonHeight(c) <= c.getMinY();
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

    /** Forge 31's hook a mod's type overrides; the vanilla types' generators are the host's. */
    public ChunkGenerator createChunkGenerator(Level level) {
        return level instanceof net.minecraft.server.level.ServerLevel s ? s.getChunkSource().getGenerator() : null;
    }

    /** Forge 31's hook for the height of the clouds. */
    public float getCloudHeight() {
        return 128.0F;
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

    /** Remembered for the next read. The world is made with the preset the file names: a mod's type has none. */
    public static void setOfProperties(net.minecraft.server.dedicated.DedicatedServerProperties properties, LegacyLevelType1152 type) {
        WRITTEN.put(properties, type == null ? NORMAL : type);
    }
}
