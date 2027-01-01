package org.kylebeep.legacyconnector.mixinplugin.late.stages;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntPredicate;
import java.util.function.Supplier;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/**
 * Generation stages through the game's own {@code ChunkStatusTasks} with the layer's mixin, an old mod's hooks on {@code ChunkStatus} and a mod that hands
 * stages to other threads; prints how often each was called.
 */
public final class Stages {
    private Stages() {}

    /** Calls of the old mod's hook on {@code generate}, of its hook on the stage's lambda, and of the game's stage itself. */
    static final AtomicInteger asked = new AtomicInteger(), hooked = new AtomicInteger(), ran = new AtomicInteger();
    static volatile Thread first, askedOn;
    private static final AtomicInteger looks = new AtomicInteger();
    private static volatile IntPredicate takes = n -> false;
    private static final ThreadLocal<Boolean> THROUGH = ThreadLocal.withInitial(() -> false);
    private static final ExecutorService OTHER = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r);
        t.setDaemon(true);
        return t;
    });

    public static void asked() {
        asked.incrementAndGet();
        askedOn = Thread.currentThread();
    }

    public static void hooked() {
        hooked.incrementAndGet();
    }

    public static void ran() {
        ran.incrementAndGet();
    }

    /** What the other mod answers at a stage's head: the stage on another thread, or null to leave it here. */
    public static CompletableFuture<ChunkAccess> hand(Supplier<CompletableFuture<ChunkAccess>> stage) {
        if (THROUGH.get() || Thread.currentThread() != first || !takes.test(looks.incrementAndGet())) return null;
        return CompletableFuture.supplyAsync(() -> {
            THROUGH.set(true);
            try {
                return stage.get().join();
            } finally {
                THROUGH.set(false);
            }
        }, OTHER);
    }

    public static void run() throws Exception {
        GameForTests.boot();
        var active = Forge1201Runtime.class.getDeclaredField("active");
        active.setAccessible(true);
        active.set(null, true);
        if (Boolean.getBoolean("stages.hooked")) {
            var hooks = org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets.class.getDeclaredMethod("hook", String.class, String.class, String.class);
            hooks.setAccessible(true);
            hooks.invoke(null, "net/minecraft/world/level/chunk/status/ChunkStatus", "oldmod/OldModLambdaMixin", "lambda$static$11");
        }
        first = Thread.currentThread();
        WorldGenContext context = new WorldGenContext(null, null, null, null, null);
        for (String way : List.of("taken", "left", "second")) {
            takes = n -> way.equals("taken") || way.equals("second") && n == 2;
            for (ChunkStatus status : List.of(ChunkStatus.STRUCTURE_REFERENCES, ChunkStatus.FEATURES, ChunkStatus.INITIALIZE_LIGHT)) {
                asked.set(0);
                hooked.set(0);
                ran.set(0);
                looks.set(0);
                ChunkAccess chunk = Allocated.of(ProtoChunk.class);
                ChunkStep step = ChunkPyramid.GENERATION_PYRAMID.getStepTo(status);
                ChunkAccess answer = step.task().doWork(context, step, null, chunk).join();
                System.out.println("HIT " + way + " " + status.getName() + "=" + asked + " " + hooked + " " + ran + " " + (askedOn == first ? "here" : "there") + " "
                        + (answer == chunk));
            }
        }
    }
}
