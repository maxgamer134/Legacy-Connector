package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.CommonPlayerSpawnInfo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.RandomSequences;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.WorldGenSettings;

/**
 * Forward stage A1: 1.16's levels and world settings. A 1.16 server level was built from a dimension type and a chunk generator (1.18: a level stem, 1.20:
 * also the shared random sequences, the overworld's when none are given); the respawn packet carried the type itself and one keep-data flag (1.20: the
 * spawn info, with the type's holder, and keep-data bits); the world settings answered whether the world is a debug or a flat one and made the default
 * overworld generator.
 */
public final class Levels1165 {
    private Levels1165() {
    }

    /** The level stem of a 1.16 {@code new ServerLevel(server, ..., dimensionType, ..., generator, ...)}. */
    public static LevelStem levelStem(MinecraftServer server, DimensionType type, ChunkGenerator generator) {
        return new LevelStem(DimensionTypes1165.holder(server, type), generator);
    }

    /** The random sequences of a 1.16 server level: none given, so the level keeps its own (as 1.21.1 does for every level but the overworld). */
    public static RandomSequences noSequences() {
        return null;
    }

    /** 1.16's {@code new ClientboundRespawnPacket(type, dimension, seed, gameType, previousGameType, debug, flat, keepAllPlayerData)}. */
    public static ClientboundRespawnPacket respawnPacket(DimensionType type, ResourceKey<Level> dimension, long seed, GameType gameType, GameType previous,
            boolean debug, boolean flat, boolean keepAllPlayerData) {
        CommonPlayerSpawnInfo info = new CommonPlayerSpawnInfo(DimensionTypes1165.holder(null, type), dimension, seed, gameType, previous, debug, flat,
                Optional.empty(), 0);
        return new ClientboundRespawnPacket(info, keepAllPlayerData ? ClientboundRespawnPacket.KEEP_ALL_DATA : 0);
    }

    /** 1.16's {@code settings.isDebug()}, which a mod's own settings class may answer itself. */
    public static boolean isDebug(WorldGenSettings settings) {
        // its own super.isDebug() asks for the plain answer
        if (org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.consume(settings, "isDebug()Z") == null && settings.getClass() != WorldGenSettings.class) {
            var own = org.kylebeep.legacyconnector.util.OwnMethods.find(settings.getClass(), "isDebug", java.lang.invoke.MethodType.methodType(boolean.class));
            if (own != null) {
                try {
                    return (boolean) own.handle().invoke(settings);
                } catch (Throwable e) {
                    throw new IllegalStateException("isDebug of " + settings.getClass().getName(), e);
                }
            }
        }
        return settings.dimensions().isDebug();
    }

    /** 1.16's {@code settings.isFlatWorld()}: the overworld generates flat. */
    public static boolean isFlatWorld(WorldGenSettings settings) {
        return settings.dimensions().overworld() instanceof FlatLevelSource;
    }

    /** 1.16's {@code settings.overworld()}: the overworld's generator. */
    public static ChunkGenerator overworld(WorldGenSettings settings) {
        return settings.dimensions().overworld();
    }

    /** 1.16's {@code WorldGenSettings.makeDefaultOverworld(biomes, noiseSettings, seed)}: the overworld's multi-noise biomes on its noise settings. */
    public static NoiseBasedChunkGenerator makeDefaultOverworld(Registry<Biome> biomes, Registry<NoiseGeneratorSettings> settings, long seed) {
        MultiNoiseBiomeSource source = MultiNoiseBiomeSource.createFromList(
                new MultiNoiseBiomeSourceParameterList(MultiNoiseBiomeSourceParameterList.Preset.OVERWORLD, biomes.asLookup()).parameters());
        return new NoiseBasedChunkGenerator(source, settings.getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD));
    }

    /** The data registries 1.16 calls read: the running server's, else the game's built-in ones. */
    static net.minecraft.core.HolderLookup.Provider registries() {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server != null ? server.registryAccess() : net.minecraft.data.registries.VanillaRegistries.createLookup();
    }

    /** 1.16's {@code new DebugLevelSource(biomes)}: the debug world on plains (1.16 placed plains too). */
    public static net.minecraft.world.level.levelgen.DebugLevelSource debugLevelSource(Registry<Biome> biomes) {
        return new net.minecraft.world.level.levelgen.DebugLevelSource(biomes.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS));
    }

    /** 1.16's {@code debugLevelSource.biomes()}: the biome registry (the server's). */
    public static Registry<Biome> debugBiomes(net.minecraft.world.level.levelgen.DebugLevelSource source) {
        return Chunks1165.biomes();
    }

    /**
     * 1.16's {@code generator.withSeed(seed)}: a mod's generator that overrides it (its own seeded copy) answers with its override; the game's own
     * generators hold no seed since 1.18 (the level's random state does), so the generator itself.
     */
    public static ChunkGenerator withSeed(ChunkGenerator generator, long seed) {
        java.lang.invoke.MethodHandle own = generator == null ? null : withSeedOverride(generator.getClass());
        if (own == null) return generator;
        try {
            ChunkGenerator seeded = (ChunkGenerator) org.kylebeep.legacyconnector.util.OwnMethods.invoke(own, generator, seed);
            return seeded != null ? seeded : generator;
        } catch (RuntimeException | LinkageError e) {
            if (WITH_SEED_FAILED.add(generator.getClass()))
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.16.5").warn("Legacy Connector: {}.withSeed failed; the generator keeps the seed it was made with",
                        generator.getClass().getName(), e);
            return generator;
        }
    }

    /**
     * 1.16's {@code DimensionGeneratorSettings.withSeed(hardcore, seed)}: when a world was made, every dimension's generator was asked for its copy for
     * the world's seed. The server builds each level from its dimension here: one whose generator overrides 1.16's {@code withSeed} gets that copy.
     */
    public static net.minecraft.world.level.dimension.LevelStem reseeded(net.minecraft.world.level.dimension.LevelStem stem, long seed) {
        if (stem == null || stem.generator() == null || withSeedOverride(stem.generator().getClass()) == null) return stem;
        ChunkGenerator seeded = withSeed(stem.generator(), seed);
        return seeded == stem.generator() ? stem : new net.minecraft.world.level.dimension.LevelStem(stem.type(), seeded);
    }

    private static final java.util.Set<Class<?>> WITH_SEED_FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> WITH_SEED = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.invoke.MethodHandle> computeValue(Class<?> type) {
            return java.util.Optional.ofNullable(ownWithSeed(type, ChunkGenerator.class));
        }
    };

    /**
     * The {@code withSeed(long)} a class declares below {@code base} (1.16's override of the game's method, which 1.18 removed), returning a
     * {@code base}; null when no class between them declares one. Shared with biome sources ({@code Biomes1165.withSeed}).
     */
    static java.lang.invoke.MethodHandle ownWithSeed(Class<?> type, Class<?> base) {
        for (Class<?> c = type; c != null && c != base && c != Object.class; c = c.getSuperclass()) {
            java.lang.invoke.MethodHandle m = org.kylebeep.legacyconnector.util.OwnMethods.own(c, "withSeed", long.class);
            if (m != null && base.isAssignableFrom(m.type().returnType())) return m;
        }
        return null;
    }

    /** A generator class's own 1.16 {@code withSeed(long)} (declared below {@code ChunkGenerator}), or null. */
    static java.lang.invoke.MethodHandle withSeedOverride(Class<?> type) {
        return WITH_SEED.get(type).orElse(null);
    }

    /**
     * 1.16's {@code new EndDragonFight(level, seed, tag)}: the fight from 1.16's saved tag ({@code DragonKilled}, {@code PreviouslyKilled}, {@code Dragon},
     * {@code IsRespawning}, {@code ExitPortalLocation} as X/Y/Z, {@code Gateways}); no {@code DragonKilled} means a world from before the fight was
     * saved, read as killed (as 1.16 did).
     */
    public static net.minecraft.world.level.dimension.end.EndDragonFight endDragonFight(net.minecraft.server.level.ServerLevel level, long seed,
            net.minecraft.nbt.CompoundTag tag) {
        return new net.minecraft.world.level.dimension.end.EndDragonFight(level, seed, dragonFightData(tag));
    }

    /** The saved 1.16 fight tag as 1.21.1's fight data ({@code super(level, seed, tag)} of a mod's own subclass of the fight passes this). */
    public static net.minecraft.world.level.dimension.end.EndDragonFight.Data dragonFightData(net.minecraft.nbt.CompoundTag tag) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.DragonFightNbt1201.toData(tag);
    }

    /** 1.16's {@code settings.stable(key)}: whether the settings are the built-in ones of that key. */
    public static boolean stable(NoiseGeneratorSettings settings, ResourceKey<NoiseGeneratorSettings> key) {
        return registries().lookup(net.minecraft.core.registries.Registries.NOISE_SETTINGS).flatMap(l -> l.get(key))
                .map(h -> h.value() == settings || h.value().equals(settings)).orElse(false);
    }

    /** 1.16's {@code FlatLevelGeneratorSettings.getDefault(biomes)}: the classic flat world. */
    public static net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings flatDefault(Registry<Biome> biomes) {
        var registries = registries();
        return net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings.getDefault(biomes.asLookup(),
                registries.lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET),
                registries.lookupOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE));
    }

    /** 1.16's {@code settings.getLayers()}: the block of each height from the bottom, as an array (a list since 1.18). */
    public static net.minecraft.world.level.block.state.BlockState[] flatLayers(net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings settings) {
        return settings.getLayers().toArray(new net.minecraft.world.level.block.state.BlockState[0]);
    }

    /** 1.16's {@code layer.setStart(y)}: 1.18 places each layer from the layers below it when the world generates, so nothing to keep. */
    public static void setLayerStart(net.minecraft.world.level.levelgen.flat.FlatLayerInfo layer, int start) {
    }

    /** The super constructor call of a mod's own debug generator, {@code DebugChunkGenerator(biomes)}: the plains biome it fills with, as 1.21.1 takes it. */
    public static net.minecraft.core.Holder.Reference<Biome> debugBiome(Registry<Biome> biomes) {
        return biomes.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS);
    }
}
