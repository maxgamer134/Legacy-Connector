package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.CustomSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.level.storage.WritableLevelData;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/**
 * Levels a 1.14 or 1.15 mod makes itself, to show another block in one place or a few blocks of its own. Their constructors ({@code =args} rows of
 * forward/1.15.2/mc-calls.tsv) took the level data, the dimension type and, for a common level, a function that makes the chunk source.
 */
public final class OwnLevels1152 {
    private OwnLevels1152() {}

    // ------------------------------------------------------------------ new Level(data, type, chunkSourceMaker, profiler, client)

    /** The profiler of a mod's own level, and with it what 1.21.1's constructor has no place for: how its chunk source is made. */
    private static final class Parts implements Supplier<ProfilerFiller> {
        private final ProfilerFiller profiler;
        private final BiFunction<Object, Object, Object> maker;
        private final LegacyDimensionType1152 type;
        private ChunkSource chunks;

        Parts(ProfilerFiller profiler, BiFunction<Object, Object, Object> maker, LegacyDimensionType1152 type) {
            this.profiler = profiler == null ? InactiveProfiler.INSTANCE : profiler;
            this.maker = maker;
            this.type = type;
        }

        @Override
        public ProfilerFiller get() {
            return profiler;
        }
    }

    public static WritableLevelData data(LevelData data) {
        return (WritableLevelData) data;
    }

    public static ResourceKey<Level> dimension(LegacyDimensionType1152 type) {
        if (type != null && type.key() != null) return type.key();
        Level level = shown(type);
        return level == null ? Level.OVERWORLD : level.dimension();
    }

    public static RegistryAccess registries(LegacyDimensionType1152 type) {
        Level level = shown(type);
        return level == null ? MigrateContext.registries() : level.registryAccess();
    }

    public static Holder<DimensionType> dimensionType(LegacyDimensionType1152 type) {
        Level level = shown(type);
        if (level != null) return level.dimensionTypeRegistration();
        ResourceKey<Level> key = dimension(type);
        return MigrateContext.registries().registryOrThrow(Registries.DIMENSION_TYPE).getHolderOrThrow(
                key == Level.NETHER ? BuiltinDimensionTypes.NETHER : key == Level.END ? BuiltinDimensionTypes.END : BuiltinDimensionTypes.OVERWORLD);
    }

    /** The running level of the type: a server's by its key; a type a mod made for its own level answers a dimension of the level it shows. */
    private static Level shown(LegacyDimensionType1152 type) {
        if (type == null) return null;
        if (type.key() == null) {
            LegacyDimension1152 dimension = type.make(null);
            return dimension == null ? null : dimension.getWorld();
        }
        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) {
            Level level = ClientLevels1152.level();
            if (level != null && level.dimension() == type.key()) return level;
        }
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.getLevel(type.key());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Supplier<ProfilerFiller> parts(LegacyDimensionType1152 type, BiFunction maker, ProfilerFiller profiler) {
        return new Parts(profiler, maker, type);
    }

    public static boolean debug() {
        return false;
    }

    public static long seed() {
        return 0L;
    }

    /** {@code level.getChunkSource()} of a level class without one: 1.15's level kept what the function made (forward/1.15.2/mc-defaults.tsv). */
    public static ChunkSource chunkSource(Object level) {
        if (!(((Level) level).getProfilerSupplier() instanceof Parts parts)) return null;
        if (parts.chunks == null && parts.maker != null) {
            LegacyDimension1152 dimension = parts.type == null ? null : parts.type.make((Level) level);
            parts.chunks = (ChunkSource) parts.maker.apply(level, dimension);
        }
        return parts.chunks;
    }

    /** The field {@code level.chunkSource}, read. */
    public static ChunkSource getChunkSource(Level level) {
        return level.getChunkSource();
    }

    /** The field {@code level.chunkSource}, written; the game's own levels keep theirs. */
    public static void setChunkSource(Level level, ChunkSource chunks) {
        if (level.getProfilerSupplier() instanceof Parts parts) parts.chunks = chunks;
    }

    // ------------------------------------------------------------------ new ServerLevel(server, executor, storage, data, type, profiler, listener)

    /**
     * Marks a server level made over a dimension that runs already. {@code ServerLevelCopy1152Mixin} gives it that level's chunks and entities: with
     * its own it read every chunk from disk again, without what has changed since, and lost what it spawned. Runs the level's work like the executor
     * the mod gave.
     */
    public static final class CopyExecutor implements Executor {
        private final Executor executor;
        public final ServerLevel of;

        CopyExecutor(Executor executor, ServerLevel of) {
            this.executor = executor;
            this.of = of;
        }

        @Override
        public void execute(Runnable task) {
            executor.execute(task);
        }
    }

    public static Executor executor(MinecraftServer server, Executor executor, LegacyDimensionType1152 type) {
        ServerLevel of = server.getLevel(dimension(type));
        return of == null ? executor : new CopyExecutor(executor, of);
    }

    public static LevelStorageSource.LevelStorageAccess storage(MinecraftServer server) {
        try {
            var field = MinecraftServer.class.getDeclaredField("storageSource");
            field.setAccessible(true);
            return (LevelStorageSource.LevelStorageAccess) field.get(server);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The server's level storage cannot be read", e);
        }
    }

    public static ServerLevelData serverData(MinecraftServer server, LevelData data) {
        return data instanceof ServerLevelData d ? d : server.getWorldData().overworldData();
    }

    /** A copy generates nothing (and must not search for the strongholds again); a dimension that does not run yet gets its own generator. */
    public static LevelStem stem(MinecraftServer server, LegacyDimensionType1152 type) {
        ServerLevel of = server.getLevel(dimension(type));
        if (of != null) return new LevelStem(of.dimensionTypeRegistration(), nothing(server));
        var stems = server.registryAccess().registryOrThrow(Registries.LEVEL_STEM);
        LevelStem stem = stems.get(Registries.levelToLevelStem(dimension(type)));
        return stem != null ? stem : new LevelStem(dimensionType(type), nothing(server));
    }

    private static ChunkGenerator nothing(MinecraftServer server) {
        return new FlatLevelSource(new FlatLevelGeneratorSettings(Optional.of(HolderSet.direct()),
                server.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS), List.of()));
    }

    public static List<CustomSpawner> spawners() {
        return List.of();
    }

    public static net.minecraft.world.RandomSequences sequences(MinecraftServer server) {
        return server.overworld() == null ? null : server.overworld().getRandomSequences();
    }

    /** {@code server.getBackgroundTaskExecutor()}. */
    public static Executor backgroundExecutor(MinecraftServer server) {
        return net.minecraft.util.Util.backgroundExecutor();
    }

    /** The dimension type of a view whose {@code getDimension()} is the mod's; read from the level's field, as the view may be that level itself. */
    public static DimensionType typeOf(LegacyDimension1152 dimension) {
        Level level = dimension == null ? null : dimension.getWorld();
        return (level == null ? dimensionType(null) : level.dimensionTypeRegistration()).value();
    }
}
