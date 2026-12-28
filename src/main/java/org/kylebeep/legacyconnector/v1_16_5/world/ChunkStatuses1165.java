package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forward stage A1: chunk statuses 1.16 mods build themselves. 1.16 let a mod create a status ({@code new ChunkStatus(name, parent, range, heightmaps,
 * type, generationTask, loadingTask)}, {@code ChunkStatus.register}/{@code registerSimple}) and, with an access transformer, put it in a vanilla status
 * field (a replacement {@code FULL} with a loading task of its own). 1.16's pipeline was {@code FULL} and its parents, so a status object alone did
 * nothing, and one written to a vanilla field under that status's own name REPLACES the status: its tasks are recorded and run in that status's place
 * by one hook at the head of 1.21.1's {@code GenerationChunkHolder.applyStep} ({@link #apply}, mixin {@code GenerationChunkHolderLegacyStatusMixin}).
 * 1.21.1 has no extension point for NEW statuses (the status list, chunk levels and both pyramids are fixed when the classes load, and NeoForge adds
 * no hook), so a mod status inserted among a replacement's parents stays inert, and so does anything else written to a vanilla field (warned once
 * each). The fields themselves keep vanilla's statuses (final in 1.21.1, read by identity). {@code HEIGHTMAPS} and
 * {@code LIQUID_CARVERS} (statuses 1.18 removed) read as the status at their place in 1.21.1's list (rows in forward/1.16.5/mc-fields.tsv).
 */
public final class ChunkStatuses1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    /** 1.21.1 status -> the mod status that replaces it (written to that status's field with that status's name). */
    private static final ConcurrentHashMap<ChunkStatus, LegacyChunkStatus> REPLACED = new ConcurrentHashMap<>();
    private static volatile boolean active;
    /** Set on a thread while a mod task's continuation runs vanilla's step, so the hook lets that call through. */
    private static final ThreadLocal<Boolean> IN_VANILLA = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private ChunkStatuses1165() {
    }

    /** 1.16's {@code ChunkStatus.GenerationTask} (the mod's lambdas implement it; never called here). */
    @FunctionalInterface
    public interface GenerationTask {
        CompletableFuture<?> doWork(ChunkStatus status, ServerLevel level, ChunkGenerator generator, StructureTemplateManager templates,
                ThreadedLevelLightEngine light, Function<ChunkAccess, CompletableFuture<?>> toFull, List<ChunkAccess> neighbours, ChunkAccess chunk);
    }

    /** 1.16's {@code ChunkStatus.SimpleGenerationTask}: a generation task without the futures. */
    @FunctionalInterface
    public interface SimpleGenerationTask extends GenerationTask {
        void doWork(ServerLevel level, ChunkGenerator generator, List<ChunkAccess> neighbours, ChunkAccess chunk);

        @Override
        default CompletableFuture<?> doWork(ChunkStatus status, ServerLevel level, ChunkGenerator generator, StructureTemplateManager templates,
                ThreadedLevelLightEngine light, Function<ChunkAccess, CompletableFuture<?>> toFull, List<ChunkAccess> neighbours, ChunkAccess chunk) {
            doWork(level, generator, neighbours, chunk);
            return CompletableFuture.completedFuture(com.mojang.datafixers.util.Either.left(chunk));
        }
    }

    /** 1.16's {@code ChunkStatus.LoadingTask} (never called here). */
    @FunctionalInterface
    public interface LoadingTask {
        CompletableFuture<?> doWork(ChunkStatus status, ServerLevel level, StructureTemplateManager templates, ThreadedLevelLightEngine light,
                Function<ChunkAccess, CompletableFuture<?>> toFull, ChunkAccess chunk);
    }

    /** A 1.16 mod's chunk status: vanilla's status fields, list and pyramids never see it. */
    public static final class LegacyChunkStatus extends ChunkStatus {
        private final String name;
        private final int range;
        private final GenerationTask generationTask;
        private final LoadingTask loadingTask;

        LegacyChunkStatus(String name, ChunkStatus parent, int range, EnumSet<Heightmap.Types> heightmaps, ChunkType type, GenerationTask generation,
                LoadingTask loading) {
            super(parent, heightmaps == null ? EnumSet.noneOf(Heightmap.Types.class) : heightmaps, type == null ? ChunkType.PROTOCHUNK : type);
            this.name = name;
            this.range = range;
            this.generationTask = generation;
            this.loadingTask = loading;
        }

        @Override
        public String getName() {
            return name;
        }

        /** 1.16's {@code getRange()}: the neighbour radius the mod gave. */
        public int legacyRange() {
            return range;
        }

        public GenerationTask generationTask() {
            return generationTask;
        }

        public LoadingTask loadingTask() {
            return loadingTask;
        }
    }

    /**
     * 1.16's {@code new ChunkStatus(name, parent, range, heightmaps, type, generationTask, loadingTask)}. A status object alone took no part in 1.16's
     * pipeline either (the pipeline was {@code FULL} and its parents); what a mod does with it is decided when it is written to a status field.
     */
    @SuppressWarnings("unchecked")
    public static ChunkStatus create(String name, ChunkStatus parent, int range, EnumSet<?> heightmaps, ChunkType type, GenerationTask generation,
            LoadingTask loading) {
        return new LegacyChunkStatus(name, parent, range, (EnumSet<Heightmap.Types>) heightmaps, type, generation, loading);
    }

    /** 1.16's private {@code ChunkStatus.register(name, parent, range, heightmaps, type, generationTask)} (reached through an access transformer). */
    public static ChunkStatus register(String name, ChunkStatus parent, int range, EnumSet<?> heightmaps, ChunkType type, GenerationTask generation) {
        return create(name, parent, range, heightmaps, type, generation, null);
    }

    /** 1.16's private {@code ChunkStatus.register(name, parent, range, heightmaps, type, generationTask, loadingTask)}. */
    public static ChunkStatus register(String name, ChunkStatus parent, int range, EnumSet<?> heightmaps, ChunkType type, GenerationTask generation,
            LoadingTask loading) {
        return create(name, parent, range, heightmaps, type, generation, loading);
    }

    /** 1.16's private {@code ChunkStatus.registerSimple(name, parent, range, heightmaps, type, simpleGenerationTask)}. */
    public static ChunkStatus registerSimple(String name, ChunkStatus parent, int range, EnumSet<?> heightmaps, ChunkType type,
            SimpleGenerationTask generation) {
        return create(name, parent, range, heightmaps, type, generation, null);
    }

    /**
     * A write to a vanilla status field. A mod status with that status's own name REPLACES it (Create's {@code FULL} with a loading task that keeps
     * marked chunks unloaded): its tasks are recorded for that 1.21.1 status and run in its place ({@link #apply}). The field itself stays (1.21.1:
     * final, the pipeline reads statuses by identity). Any other value is ignored with a warning, and a mod status the replacement's parents
     * pass through that 1.21.1 does not have (an inserted status) stays inert, with a warning: 1.21.1's status list and pyramids are fixed.
     */
    static void ignoreWrite(String field, ChunkStatus value) {
        ChunkStatus target = vanillaStatus(field);
        if (value instanceof LegacyChunkStatus legacy && target != null && sameName(legacy.getName(), target)) {
            for (ChunkStatus p = legacy.getParent(); p != null && p != p.getParent(); p = p.getParent()) {
                if (p instanceof LegacyChunkStatus inserted && !isVanillaName(inserted.getName()) && WARNED.add("status:" + inserted.getName())) {
                    LOG.warn("A 1.16 mod inserts chunk status '{}' before '{}': 1.21.1 has no extension point for new chunk statuses (the status list "
                            + "and pyramids are fixed), so its generation and loading tasks never run", inserted.getName(), legacy.getName());
                }
            }
            REPLACED.put(target, legacy);
            active = true;
            if (WARNED.add("replaced:" + field)) {
                LOG.info("A 1.16 mod replaces chunk status '{}': its generation and loading tasks run in that status's place", legacy.getName());
            }
            return;
        }
        if (WARNED.add("field:" + field)) {
            LOG.warn("A 1.16 mod writes {} to ChunkStatus.{}: 1.21.1 has no extension point for chunk statuses, vanilla's status stays and the "
                    + "value's tasks never run", value == null ? "null" : "'" + value.getName() + "'", field);
        }
    }

    private static ChunkStatus vanillaStatus(String field) {
        return switch (field) {
            case "EMPTY" -> ChunkStatus.EMPTY;
            case "STRUCTURE_STARTS" -> ChunkStatus.STRUCTURE_STARTS;
            case "STRUCTURE_REFERENCES" -> ChunkStatus.STRUCTURE_REFERENCES;
            case "BIOMES" -> ChunkStatus.BIOMES;
            case "NOISE" -> ChunkStatus.NOISE;
            case "SURFACE" -> ChunkStatus.SURFACE;
            case "CARVERS" -> ChunkStatus.CARVERS;
            case "FEATURES" -> ChunkStatus.FEATURES;
            case "LIGHT" -> ChunkStatus.LIGHT;
            case "SPAWN" -> ChunkStatus.SPAWN;
            case "FULL" -> ChunkStatus.FULL;
            default -> null;   // HEIGHTMAPS and LIQUID_CARVERS: 1.21.1 has no such status
        };
    }

    private static String path(ChunkStatus vanilla) {
        net.minecraft.resources.Identifier key = net.minecraft.core.registries.BuiltInRegistries.CHUNK_STATUS.getKey(vanilla);
        return key == null ? "" : key.getPath();
    }

    private static boolean sameName(String name, ChunkStatus vanilla) {
        String path = path(vanilla);
        return name != null && (name.equals(path) || name.equals("minecraft:" + path));
    }

    private static boolean isVanillaName(String name) {
        for (ChunkStatus s : ChunkStatus.getStatusList()) if (sameName(name, s)) return true;
        return name != null && (name.equals("heightmaps") || name.equals("liquid_carvers"));
    }

    /** The mod status recorded for a 1.21.1 status, or null; for tests. */
    static LegacyChunkStatus replacement(ChunkStatus status) {
        return REPLACED.get(status);
    }

    static void clearReplacements() {
        REPLACED.clear();
        active = false;
    }

    /** Whether any status has a mod replacement (the hook's one check when none does). */
    public static boolean active() {
        return active;
    }

    /**
     * The hook at the head of {@code GenerationChunkHolder.applyStep}, called only when the holder starts the status (its status bump): a
     * replaced status runs the mod's task instead of vanilla's step. 1.16 ran a status's LOADING task for a chunk that already had the status
     * (read from disk) and its GENERATION task otherwise, as 1.21.1 picks its loading or generation pyramid (the step passed in is from one of
     * them); the 1.16 {@code Function} the task gets runs vanilla's step (1.16: the chunk map's continuation). The task's 1.16 result maps back:
     * {@code Either.left} is the step's result, {@code Either.right} or 1.21.1's {@code UNLOADED_CHUNK_FUTURE} (which 1.16's
     * {@code ChunkHolder.UNLOADED_CHUNK_FUTURE} reads as) leaves the chunk unloaded, as vanilla answers for a status it disallows. Null: run vanilla.
     */
    public static java.util.concurrent.CompletableFuture<net.minecraft.server.level.ChunkResult<ChunkAccess>> apply(
            net.minecraft.server.level.GenerationChunkHolder holder, net.minecraft.world.level.chunk.status.ChunkStep step,
            net.minecraft.world.level.chunk.status.WorldGenContext context, net.minecraft.util.StaticCache2D<net.minecraft.server.level.GenerationChunkHolder> cache,
            java.util.function.Supplier<java.util.concurrent.CompletableFuture<net.minecraft.server.level.ChunkResult<ChunkAccess>>> vanilla) {
        if (IN_VANILLA.get()) return null;
        ChunkStatus status = step.targetStatus();
        LegacyChunkStatus legacy = REPLACED.get(status);
        if (legacy == null || context == null) return null;
        ChunkAccess chunk = holder.getChunkIfPresentUnchecked(status.getParent());
        if (chunk == null) return null;
        // vanilla picks the loading pyramid for a chunk whose saved status is at or past this one (ChunkGenerationTask), as 1.16 ran the
        // loading task for a chunk that already had the status
        boolean loading = step == net.minecraft.world.level.chunk.status.ChunkPyramid.LOADING_PYRAMID.getStepTo(status);
        if (loading ? legacy.loadingTask() == null : legacy.generationTask() == null) return null;
        int cx = holder.getPos().x;
        int cz = holder.getPos().z;
        return bridge(legacy.getName(), next -> loading
                ? legacy.loadingTask().doWork(legacy, context.level(), context.structureManager(), context.lightEngine(), next, chunk)
                : legacy.generationTask().doWork(legacy, context.level(), context.generator(), context.structureManager(), context.lightEngine(), next,
                        neighbours(cache, cx, cz, status.getParent(), legacy.legacyRange()), chunk), vanilla,
                net.minecraft.server.level.GenerationChunkHolder.UNLOADED_CHUNK);
    }

    /**
     * 1.16's {@code status.generate(level, generator, templates, light, toFull, chunks)} (MCP {@code doGenerationWork}), which a mod calls to run one
     * status over a square of chunks it holds (Just Enough Resources' profiler): the status's task on the list's centre chunk. A mod's own status runs
     * its 1.16 task; {@code full} hands the chunk to {@code toFull}, as 1.16's full task did; any other status runs 1.21.1's step to it over the given
     * chunks (a cache of them around the centre, {@link Regions1165#cache}), with the level's generation context and the generator, templates and
     * light engine passed in. The future holds 1.16's {@code Either.left(chunk)}; a step that throws completes it exceptionally, as 1.16's did.
     */
    public static CompletableFuture<?> generate(ChunkStatus status, ServerLevel level, ChunkGenerator generator, StructureTemplateManager templates,
            ThreadedLevelLightEngine light, Function<ChunkAccess, CompletableFuture<?>> toFull, List<ChunkAccess> chunks) {
        ChunkAccess center = Regions1165.center(chunks);
        if (status instanceof LegacyChunkStatus legacy && legacy.generationTask() != null) {
            return legacy.generationTask().doWork(legacy, level, generator, templates, light, toFull, chunks, center);
        }
        if (status == ChunkStatus.FULL) return toFull.apply(center);
        try {
            net.minecraft.world.level.chunk.status.ChunkStep step = net.minecraft.world.level.chunk.status.ChunkPyramid.GENERATION_PYRAMID.getStepTo(status);
            net.minecraft.world.level.chunk.status.WorldGenContext base =
                    ((org.kylebeep.legacyconnector.mixin.ChunkMapWorldGenContextAccess) level.getChunkSource().chunkMap).legacyconnector$worldGenContext();
            net.minecraft.world.level.chunk.status.WorldGenContext context = new net.minecraft.world.level.chunk.status.WorldGenContext(level,
                    generator != null ? generator : base.generator(), templates != null ? templates : base.structureManager(),
                    light != null ? light : base.lightEngine(), base.mainThreadMailBox());
            return step.apply(context, Regions1165.cache(chunks), center).thenApply(com.mojang.datafixers.util.Either::left);
        } catch (RuntimeException | LinkageError e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    /** 1.16's neighbour list: the chunks within the status's range, rows of x for each z, at the parent status (what the cache holds). */
    private static List<ChunkAccess> neighbours(net.minecraft.util.StaticCache2D<net.minecraft.server.level.GenerationChunkHolder> cache, int cx, int cz,
            ChunkStatus parent, int range) {
        List<ChunkAccess> out = new java.util.ArrayList<>();
        for (int dz = -range; dz <= range; dz++) {
            for (int dx = -range; dx <= range; dx++) {
                if (!cache.contains(cx + dx, cz + dz)) continue;
                net.minecraft.server.level.GenerationChunkHolder h = cache.get(cx + dx, cz + dz);
                ChunkAccess c = h == null ? null : h.getChunkIfPresentUnchecked(parent);
                if (c != null) out.add(c);
            }
        }
        return out;
    }

    /**
     * The mod task with a 1.16 continuation that runs vanilla's step, its 1.16 result mapped to a 1.21.1 one. Never throws: a task that throws or
     * answers nothing usable runs vanilla's step (logged once per status). Thread-safe: the continuation marks only the calling thread, around
     * vanilla's step, so the hook lets that nested call through on whatever thread the task runs it.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static <C> java.util.concurrent.CompletableFuture<net.minecraft.server.level.ChunkResult<C>> bridge(String name,
            Function<Function<ChunkAccess, CompletableFuture<?>>, CompletableFuture<?>> task,
            java.util.function.Supplier<java.util.concurrent.CompletableFuture<net.minecraft.server.level.ChunkResult<C>>> vanilla,
            net.minecraft.server.level.ChunkResult<C> unloaded) {
        java.util.concurrent.atomic.AtomicBoolean continued = new java.util.concurrent.atomic.AtomicBoolean();
        Function<ChunkAccess, CompletableFuture<?>> next = ignored -> {
            continued.set(true);
            return runVanilla(vanilla).thenApply(r -> r.isSuccess() ? com.mojang.datafixers.util.Either.left(r.orElse(null))
                    : com.mojang.datafixers.util.Either.right(r));
        };
        CompletableFuture<?> out;
        try {
            out = task.apply(next);
        } catch (Throwable t) {
            failed(name, t);
            return continued.get() ? CompletableFuture.completedFuture(unloaded) : runVanilla(vanilla);
        }
        if (out == null) {
            failed(name, null);
            return continued.get() ? CompletableFuture.completedFuture(unloaded) : runVanilla(vanilla);
        }
        return ((CompletableFuture<Object>) out).handle((value, error) -> {
            if (error != null) {
                failed(name, error);
                return continued.get() ? CompletableFuture.completedFuture(unloaded) : runVanilla(vanilla);
            }
            if (value instanceof net.minecraft.server.level.ChunkResult result) {
                return CompletableFuture.completedFuture((net.minecraft.server.level.ChunkResult<C>) result);
            }
            if (value instanceof com.mojang.datafixers.util.Either either) {
                java.util.Optional<?> left = either.left();
                if (left.isPresent()) {
                    if (continued.get()) return CompletableFuture.completedFuture(net.minecraft.server.level.ChunkResult.of((C) left.get()));
                    // a chunk the task made itself, without vanilla's step: 1.21.1's holder must still record the status
                    if (WARNED.add("own:" + name)) LOG.warn("Chunk status '{}' of a 1.16 mod answered a chunk without running the status; vanilla's step runs", name);
                    return runVanilla(vanilla);
                }
                Object right = either.right().orElse(null);
                return CompletableFuture.completedFuture(right instanceof net.minecraft.server.level.ChunkResult r ? (net.minecraft.server.level.ChunkResult<C>) r : unloaded);
            }
            return CompletableFuture.completedFuture(unloaded);
        }).thenCompose(f -> f);
    }

    /**
     * A replaced status that answered "unloaded" (Create's loading worker for a chunk {@code /create util chunk unload} marked): vanilla's step,
     * which completes the holder's own future for the status ({@code completeFuture}), never ran, so whoever waits on that future
     * ({@code ServerChunkCache.getChunk}, the full-chunk future) would wait forever. 1.16's answer reached them as a loading failure ("Chunk not
     * there when requested"); 1.21.1 answers a status it disallows the same way, by completing the pending futures from that status up with
     * {@code UNLOADED_CHUNK} and clearing them ({@code GenerationChunkHolder.failAndClearPendingFuture}), so a later request schedules the status
     * again. Lock-free like vanilla's: a future another thread completed with a chunk is left alone, and a slot another thread already replaced
     * is not cleared.
     */
    public static <C> void failPending(java.util.concurrent.atomic.AtomicReferenceArray<CompletableFuture<net.minecraft.server.level.ChunkResult<C>>> futures,
            int from, net.minecraft.server.level.ChunkResult<C> unloaded) {
        for (int k = Math.max(0, from); k < futures.length(); k++) {
            CompletableFuture<net.minecraft.server.level.ChunkResult<C>> pending = futures.get(k);
            if (pending != null && pending.complete(unloaded)) futures.compareAndSet(k, pending, null);
        }
    }

    private static <C> CompletableFuture<net.minecraft.server.level.ChunkResult<C>> runVanilla(
            java.util.function.Supplier<CompletableFuture<net.minecraft.server.level.ChunkResult<C>>> vanilla) {
        boolean was = IN_VANILLA.get();
        IN_VANILLA.set(true);
        try {
            return vanilla.get();
        } finally {
            IN_VANILLA.set(was);
        }
    }

    private static void failed(String name, Throwable error) {
        if (WARNED.add("failed:" + name)) LOG.error("Chunk status '{}' of a 1.16 mod failed; vanilla's step runs in its place", name, error);
    }

    /** Whether a warning was logged for this key ({@code status:<name>} or {@code field:<FIELD>}); for tests. */
    static boolean warned(String key) {
        return WARNED.contains(key);
    }

    public static void putEmpty(ChunkStatus value) { ignoreWrite("EMPTY", value); }
    public static void putStructureStarts(ChunkStatus value) { ignoreWrite("STRUCTURE_STARTS", value); }
    public static void putStructureReferences(ChunkStatus value) { ignoreWrite("STRUCTURE_REFERENCES", value); }
    public static void putBiomes(ChunkStatus value) { ignoreWrite("BIOMES", value); }
    public static void putNoise(ChunkStatus value) { ignoreWrite("NOISE", value); }
    public static void putSurface(ChunkStatus value) { ignoreWrite("SURFACE", value); }
    public static void putCarvers(ChunkStatus value) { ignoreWrite("CARVERS", value); }
    public static void putLiquidCarvers(ChunkStatus value) { ignoreWrite("LIQUID_CARVERS", value); }
    public static void putFeatures(ChunkStatus value) { ignoreWrite("FEATURES", value); }
    public static void putLight(ChunkStatus value) { ignoreWrite("LIGHT", value); }
    public static void putSpawn(ChunkStatus value) { ignoreWrite("SPAWN", value); }
    public static void putHeightmaps(ChunkStatus value) { ignoreWrite("HEIGHTMAPS", value); }
    public static void putFull(ChunkStatus value) { ignoreWrite("FULL", value); }
}
