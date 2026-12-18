package org.kylepitcock.legacyconnector.core.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;
import org.junit.jupiter.api.Test;

class GuardedReloadListenersTest {
    private static final Map<String, String> OWNERS = Map.of("somemod", "somemod", "legacyconnector", "legacyconnector");

    private static StackTraceElement frame(String module, String cls) {
        return new StackTraceElement("TRANSFORMER", module, "1.0", cls, "run", "X.java", 1);
    }

    private static Throwable thrownAt(String message, StackTraceElement... frames) {
        Throwable t = new IllegalStateException(message);
        t.setStackTrace(frames);
        return t;
    }

    @Test
    void blamesTheTranslatedModOnTheInnermostCause() {
        Throwable cause = thrownAt("inner", frame("minecraft", "net.minecraft.client.Foo"), frame("somemod", "com.example.Model"));
        Throwable outer = new java.util.concurrent.CompletionException(cause);
        outer.setStackTrace(new StackTraceElement[] {frame("minecraft", "net.minecraft.client.Minecraft")});
        assertEquals("somemod", GuardedReloadListeners.blame(outer, OWNERS::get));
    }

    @Test
    void blamesTheLayerAndLooksAtSuppressedExceptions() {
        Throwable outer = thrownAt("outer", frame("minecraft", "net.minecraft.client.Minecraft"));
        outer.addSuppressed(thrownAt("suppressed", frame("legacyconnector", "org.kylepitcock.legacyconnector.X")));
        assertEquals("legacyconnector", GuardedReloadListeners.blame(outer, OWNERS::get));
    }

    @Test
    void blamesTranslatedMixinHandlersMergedIntoMinecraft() {
        Throwable t = thrownAt("mixin", frame("minecraft", "net.minecraft.client.Minecraft"));
        t.setStackTrace(new StackTraceElement[] {new StackTraceElement("TRANSFORMER", "minecraft", "1.0", "net.minecraft.client.Minecraft",
                "wrapOperation$bcd012$somemod$reload", "Minecraft.java", 1)});
        assertEquals("somemod", GuardedReloadListeners.blame(t, module -> module.equals("minecraft") ? null : OWNERS.get(module),
                method -> org.kylepitcock.legacyconnector.v1_20_1.migrate.ModOwners1201.ofMixinMethod(method, OWNERS::containsKey)));
    }

    @Test
    void aFailureOutsideModCodeIsNotBlamed() {
        Throwable t = thrownAt("bad pack", frame("minecraft", "net.minecraft.client.renderer.texture.SpriteLoader"), frame(null, "java.lang.Thread"));
        assertNull(GuardedReloadListeners.blame(t, OWNERS::get));
        assertNull(GuardedReloadListeners.blame(null, OWNERS::get));
    }

    private static final class Throwing implements PreparableReloadListener {
        @Override
        public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources, ProfilerFiller preparationsProfiler,
                ProfilerFiller reloadProfiler, Executor backgroundExecutor, Executor gameExecutor) {
            throw new IllegalStateException("broken listener");
        }
    }

    private static final class FailsAfterBarrier implements PreparableReloadListener {
        @Override
        public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources, ProfilerFiller preparationsProfiler,
                ProfilerFiller reloadProfiler, Executor backgroundExecutor, Executor gameExecutor) {
            return barrier.wait(null).thenRun(() -> {
                throw new IllegalStateException("fails in apply");
            });
        }
    }

    private static final class FailsSynchronouslyAfterBarrier implements PreparableReloadListener {
        @Override
        public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources, ProfilerFiller preparationsProfiler,
                ProfilerFiller reloadProfiler, Executor backgroundExecutor, Executor gameExecutor) {
            barrier.wait(null);
            throw new AssertionError("fails after barrier");
        }
    }

    private static CompletableFuture<Void> run(PreparableReloadListener listener, AtomicInteger waits) {
        PreparableReloadListener.PreparationBarrier barrier = new PreparableReloadListener.PreparationBarrier() {
            @Override
            public <T> CompletableFuture<T> wait(T value) {
                waits.incrementAndGet();
                return CompletableFuture.completedFuture(value);
            }
        };
        return listener.reload(barrier, ResourceManager.Empty.INSTANCE, InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE, Runnable::run, Runnable::run);
    }

    @Test
    void aThrowingListenerCompletesAndPassesTheBarrierOnce() throws Exception {
        AtomicInteger waits = new AtomicInteger();
        run(GuardedReloadListeners.guardFor(new Throwing(), "somemod"), waits).get(5, TimeUnit.SECONDS);
        assertEquals(1, waits.get());
        AtomicInteger late = new AtomicInteger();
        run(GuardedReloadListeners.guardFor(new FailsAfterBarrier(), "somemod"), late).get(5, TimeUnit.SECONDS);
        assertEquals(1, late.get());
    }

    /** A barrier like Minecraft's: completes when every listener has passed it. */
    private static final class SharedBarrier implements PreparableReloadListener.PreparationBarrier {
        private final CompletableFuture<Void> all = new CompletableFuture<>();
        private int waiting;

        SharedBarrier(int listeners) {
            waiting = listeners;
        }

        @Override
        public synchronized <T> CompletableFuture<T> wait(T value) {
            if (--waiting == 0) all.complete(null);
            return all.thenApply(x -> value);
        }
    }

    private static final class Works implements PreparableReloadListener {
        final java.util.List<String> log;

        Works(java.util.List<String> log) {
            this.log = log;
        }

        @Override
        public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources, ProfilerFiller p, ProfilerFiller a, Executor bg, Executor game) {
            return CompletableFuture.runAsync(() -> log.add("prepared"), bg).thenCompose(barrier::wait).thenRunAsync(() -> log.add("applied"), game);
        }
    }

    private static final class FailsPreparing implements PreparableReloadListener {
        @Override
        public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources, ProfilerFiller p, ProfilerFiller a, Executor bg, Executor game) {
            return CompletableFuture.<Void>supplyAsync(() -> {
                throw new IllegalArgumentException("Trailing slash in path flywheel/shaders/");
            }, bg).thenCompose(barrier::wait);
        }
    }

    private static final class Recursing implements PreparableReloadListener {
        @Override
        public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources, ProfilerFiller p, ProfilerFiller a, Executor bg, Executor game) {
            return reload(barrier, resources, p, a, bg, game);
        }
    }

    /** Every listener started together on one barrier, as SimpleReloadInstance does; the reload is all of them (fail-fast). */
    private static CompletableFuture<java.util.List<Void>> reloadTogether(java.util.List<PreparableReloadListener> listeners) {
        SharedBarrier barrier = new SharedBarrier(listeners.size());
        java.util.List<CompletableFuture<Void>> futures = new java.util.ArrayList<>();
        for (PreparableReloadListener l : listeners) {
            futures.add(l.reload(barrier, ResourceManager.Empty.INSTANCE, InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE, Runnable::run, Runnable::run));
        }
        return net.minecraft.Util.sequenceFailFast(futures);
    }

    @Test
    void theOtherListenersPrepareAndApplyWhenOneFails() throws Exception {
        for (PreparableReloadListener bad : java.util.List.of(new FailsPreparing(), new FailsAfterBarrier(), new Throwing(), new Recursing())) {
            java.util.List<String> log = new java.util.ArrayList<>();
            reloadTogether(java.util.List.of(GuardedReloadListeners.guardFor(bad, "somemod"), new Works(log))).get(5, TimeUnit.SECONDS);
            assertEquals(java.util.List.of("prepared", "applied"), log, bad.getClass().getSimpleName() + ": the reload completes, the other listener ran");
        }
    }

    @Test
    void anUnguardedListenerStillFailsTheReload() {
        java.util.List<String> log = new java.util.ArrayList<>();
        assertTrue(reloadTogether(java.util.List.of(new Works(log), new FailsAfterBarrier())).isCompletedExceptionally());
    }

    @Test
    void aTranslatedJarTheModuleTestMissesIsStillGuarded() {
        var saved = GuardedReloadListeners.translatedOwner;
        try {
            GuardedReloadListeners.translatedOwner = c -> c == FailsPreparing.class ? "nested" : null;
            PreparableReloadListener nested = new FailsPreparing();
            assertNotSame(nested, GuardedReloadListeners.guard(nested), "owned by a translated mod: guarded");
            PreparableReloadListener other = new Works(new java.util.ArrayList<>());
            assertSame(other, GuardedReloadListeners.guard(other), "not translated: left alone");
        } finally {
            GuardedReloadListeners.translatedOwner = saved;
        }
    }

    @Test
    void synchronousErrorsAreContained() throws Exception {
        AtomicInteger waits = new AtomicInteger();
        run(GuardedReloadListeners.guardFor(new FailsSynchronouslyAfterBarrier(), "somemod"), waits).get(5, TimeUnit.SECONDS);
        assertEquals(1, waits.get());
    }

    @Test
    void aFailedListenerWaitsForItsPendingBarrierBeforeCompleting() throws Exception {
        CompletableFuture<Object> pending = new CompletableFuture<>();
        PreparableReloadListener.PreparationBarrier barrier = new PreparableReloadListener.PreparationBarrier() {
            @SuppressWarnings("unchecked")
            @Override
            public <T> CompletableFuture<T> wait(T value) {
                return (CompletableFuture<T>) (CompletableFuture<?>) pending;
            }
        };
        PreparableReloadListener listener = new PreparableReloadListener() {
            @Override
            public CompletableFuture<Void> reload(PreparationBarrier received, ResourceManager resources, ProfilerFiller preparationsProfiler,
                    ProfilerFiller reloadProfiler, Executor backgroundExecutor, Executor gameExecutor) {
                received.wait(null);
                throw new IllegalStateException("fails while barrier is pending");
            }
        };
        CompletableFuture<Void> guarded = GuardedReloadListeners.guardFor(listener, "somemod").reload(barrier, ResourceManager.Empty.INSTANCE,
                InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE, Runnable::run, Runnable::run);
        assertFalse(guarded.isDone());
        pending.complete(null);
        guarded.get(5, TimeUnit.SECONDS);
    }

    @Test
    void theSameListenerGuardedTwiceIsOneListener() {
        PreparableReloadListener raw = new Throwing();
        PreparableReloadListener a = GuardedReloadListeners.guardFor(raw, "somemod");
        PreparableReloadListener b = GuardedReloadListeners.guardFor(raw, "somemod");
        assertNotSame(a, b);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertSame(a, GuardedReloadListeners.guardFor(a, "somemod"));
        assertTrue(new java.util.ArrayList<>(java.util.List.of(a)).contains(b));
    }
}
