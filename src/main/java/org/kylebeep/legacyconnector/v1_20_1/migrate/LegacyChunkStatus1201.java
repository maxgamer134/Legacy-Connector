package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.kylebeep.legacyconnector.core.ServerWork;

/**
 * 1.20.1's {@code ChunkStatus.generate(Executor, ServerLevel, ChunkGenerator, StructureTemplateManager, ThreadedLevelLightEngine, Function, List)}: the entry
 * every generation stage went through, which mods hooked at its head (libraries handing the seed and dimension to a biome source before it is sampled).
 * 1.21.1 has no such method; each stage is a static task of {@code ChunkStatusTasks} that gets a {@code WorldGenContext}. The layer puts the method back on
 * {@code ChunkStatus} ({@code ChunkStatusGenerateLegacy1201Mixin}, an {@code E} row, applied before the mods' mixins) and the tasks ask it first
 * ({@code ChunkStatusTasksLegacy1201Mixin}). The put-back does nothing of its own: the stage then runs as 1.21.1 runs it.
 */
public final class LegacyChunkStatus1201 {
    private LegacyChunkStatus1201() {
    }

    /** The put-back method, implemented on {@code ChunkStatus} by the layer's mixin. */
    public interface Generates {
        CompletableFuture<?> generate(Executor executor, ServerLevel level, ChunkGenerator generator, StructureTemplateManager templates,
                                      ThreadedLevelLightEngine light, Function<?, ?> function, List<?> chunks);

        /** The put-back lambda of this status's stage; what it answers, null for a stage that answered nothing. */
        CompletableFuture<?> lc$stage(Executor executor, ServerLevel level, ChunkGenerator generator, StructureTemplateManager templates, ThreadedLevelLightEngine light,
                                      List<ChunkAccess> chunks, ChunkAccess chunk);
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/ChunkStatus1201");
    /** The one completed future the put-back answers with (no allocation per call). */
    public static final CompletableFuture<Object> DONE = CompletableFuture.completedFuture(null);

    /**
     * What a generation task asks first: the put-back of its stage, with the context's level, generator, templates and light engine and the chunks around. Does nothing (one
     * volatile read) unless a legacy 1.20.1 mod is loaded, and never throws into chunk generation (each failing hook is logged once with its mod, then counted).
     */
    public static void enter(ChunkStep step, WorldGenContext context, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk) {
        if (!org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.active()) return;
        ChunkStatus status = step.targetStatus();
        try {
            if (status instanceof Generates g && context != null) {
                ServerWork.step(() -> g.generate(Runnable::run, context.level(), context.generator(), context.structureManager(), context.lightEngine(), null,
                        chunks(step, cache, chunk, chunk.getPos())));
            }
        } catch (Throwable t) {
            org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "ChunkStatus.generate hook", null, String.valueOf(status), t);
        }
    }

    /** Read once, when the first chunk is generated: {@code ChunkStatus} and its mixins are there by then. */
    private static final class Hooked {
        static final boolean STAGES = org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets.hooksAny("net/minecraft/world/level/chunk/status/ChunkStatus",
                java.util.stream.IntStream.of(2, 4, 6, 8, 9, 10, 11, 12, 14, 16).mapToObj(i -> "lambda$static$" + i).collect(java.util.stream.Collectors.toSet()));
    }

    /** Whether a legacy mod hooks one of 1.20.1's stages of chunk generation (the lambdas of {@code ChunkStatus}). */
    public static boolean stagesHooked() {
        return org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.active() && Hooked.STAGES;
    }

    /** A chunk's stage that {@link #begin} is running again, past the head it came from. */
    private record Again(ChunkAccess chunk, ChunkStatus status) {}

    /** Not kept by thread: a mod that hands stages to other threads may take the second call, though it left the first one here. */
    private static final java.util.Set<Again> AGAIN = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * The head of a generation task: {@link #enter}, then the stage through the put-back of its old lambda when a mod hooks one.
     *
     * @return what the task answers, null when it goes on as the game has it
     */
    public static CompletableFuture<ChunkAccess> begin(ChunkStep step, WorldGenContext context, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk) {
        if (!org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.active() || again(chunk, step.targetStatus())) return null;
        enter(step, context, cache, chunk);
        if (!stagesHooked()) return null;
        return ServerWork.step(() -> stage(step, context, cache, chunk, () -> rerun(chunk, step.targetStatus(), () -> step.task().doWork(context, step, cache, chunk))));
    }

    /** Whether the task was called by {@link #rerun} for this chunk: it runs once more, without the hooks. */
    static boolean again(ChunkAccess chunk, ChunkStatus status) {
        return chunk != null && !AGAIN.isEmpty() && AGAIN.remove(new Again(chunk, status));
    }

    static CompletableFuture<ChunkAccess> rerun(ChunkAccess chunk, ChunkStatus status, Supplier<CompletableFuture<ChunkAccess>> task) {
        Again mark = new Again(chunk, status);
        AGAIN.add(mark);
        CompletableFuture<ChunkAccess> done = null;
        try {
            return done = task.get();
        } finally {
            // it may come to its head on another thread only after this
            if (done == null || done.isDone()) AGAIN.remove(mark);
            else done.whenComplete((c, failure) -> AGAIN.remove(mark));
        }
    }

    /** Surface and carvers: {@code work}, the generator's call, through the put-back of the stage's old lambda when a mod hooks one. */
    public static void during(WorldGenRegion region, ChunkAccess chunk, Runnable work) {
        if (!stagesHooked()) {
            work.run();
            return;
        }
        // what the step was called with, from the region it made: the call may run on another thread, where the step's own variables are gone
        ChunkStep step = region.generatingStep;
        StaticCache2D<GenerationChunkHolder> cache = region.cache;
        WorldGenContext context = ((org.kylebeep.legacyconnector.mixin.ChunkMapWorldGenContextAccess) region.getLevel().getChunkSource().chunkMap)
                .legacyconnector$worldGenContext();
        ServerWork.step(() -> stage(step, context, cache, chunk, () -> {
            work.run();
            return CompletableFuture.completedFuture(chunk);
        }));
    }

    /** The chunks a stage reads, which its put-back lambda gets as the old list, with the 1.21.1 task it stands for. */
    static final class Stage extends java.util.AbstractList<ChunkAccess> {
        private final List<ChunkAccess> chunks;
        private final java.util.function.Supplier<CompletableFuture<ChunkAccess>> task;
        private boolean reached;
        private CompletableFuture<ChunkAccess> done;

        Stage(List<ChunkAccess> chunks, java.util.function.Supplier<CompletableFuture<ChunkAccess>> task) {
            this.chunks = chunks;
            this.task = task;
        }

        @Override
        public ChunkAccess get(int index) {
            return chunks.get(index);
        }

        @Override
        public int size() {
            return chunks.size();
        }
    }

    /** From a put-back's body: no hook left the stage out. */
    public static void reached(List<ChunkAccess> chunks) {
        if (chunks instanceof Stage s) s.reached = true;
    }

    /** From a put-back's body: the stage's 1.21.1 task. */
    public static CompletableFuture<ChunkAccess> run(List<ChunkAccess> chunks) {
        if (!(chunks instanceof Stage s)) throw new IllegalStateException("a chunk stage without its task");
        s.reached = true;
        return s.done = s.task.get();
    }

    /** 1.20.1's answer of a stage. */
    public static CompletableFuture<com.mojang.datafixers.util.Either<ChunkAccess, ?>> either(CompletableFuture<ChunkAccess> done) {
        return done.thenApply(com.mojang.datafixers.util.Either::left);
    }

    /**
     * A generation stage through the put-back of 1.20.1's lambda: {@code task} is what 1.21.1 does there. A hook that cancels the lambda leaves the stage out
     * and the chunk goes on as it is; one that throws before the stage began is reported and the stage runs.
     */
    public static CompletableFuture<ChunkAccess> stage(ChunkStep step, WorldGenContext context, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
                                                       java.util.function.Supplier<CompletableFuture<ChunkAccess>> task) {
        if (!(step.targetStatus() instanceof Generates g)) return task.get();
        Stage stage = new Stage(chunks(step, cache, chunk, chunk.getPos()), task);
        CompletableFuture<?> answer;
        try {
            answer = g.lc$stage(Runnable::run, context.level(), context.generator(), context.structureManager(), context.lightEngine(), stage, chunk);
        } catch (RuntimeException | Error t) {
            if (stage.reached) throw t;
            org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "ChunkStatus stage hook", null, String.valueOf(step.targetStatus()), t);
            return task.get();
        }
        if (answer != null) return answer.thenApply(a -> chunkOf(a, chunk));
        return stage.done != null ? stage.done : CompletableFuture.completedFuture(chunk);
    }

    /** The chunk in 1.20.1's answer ({@code Either} of the chunk or a failure). */
    static ChunkAccess chunkOf(Object answer, ChunkAccess chunk) {
        if (answer instanceof com.mojang.datafixers.util.Either<?, ?> e) answer = e.left().orElse(null);
        return answer instanceof ChunkAccess c ? c : chunk;
    }

    /**
     * The list {@code generate} got: the square of chunks the stage may read, row by row (z, then x), the chunk itself in the middle, where mods take it from
     * ({@code chunks.get(chunks.size() / 2)}). Looked up when asked.
     */
    static List<ChunkAccess> chunks(ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk, ChunkPos pos) {
        int radius = step.directDependencies().getRadius(), width = 2 * radius + 1;
        return new java.util.AbstractList<>() {
            @Override
            public ChunkAccess get(int index) {
                java.util.Objects.checkIndex(index, size());
                int dx = index % width - radius, dz = index / width - radius;
                if (dx == 0 && dz == 0) return chunk;
                return cache.get(pos.x + dx, pos.z + dz).getChunkIfPresentUnchecked(step.directDependencies().get(Math.max(Math.abs(dx), Math.abs(dz))));
            }

            @Override
            public int size() {
                return width * width;
            }
        };
    }
}
