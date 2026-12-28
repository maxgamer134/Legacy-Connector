package org.kylebeep.legacyconnector.client;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import org.slf4j.LoggerFactory;

/**
 * Runs a piece of a resource reload where older versions ran all of it: on the game's thread, which has the GL context. The modern game prepares its
 * resources on worker threads, where a GL call of a mod ends the program ("No context is current").
 */
public final class GameThreadCalls {
    /** How long the game's thread may take to get to it. It only takes nothing at all when it waits for the reload itself. */
    private static final long PATIENCE_MS = 60_000;

    private GameThreadCalls() {}

    /** Runs {@code work} on the game's thread and waits for it; what it throws is thrown here. */
    public static void run(String what, Runnable work) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null) work.run();
        else run(what, mc::isSameThread, mc::schedule, PATIENCE_MS, () -> {
            try {
                work.run();
            } finally {
                // the game remembers which vertex array it bound last; a mod that made its own has bound another
                if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) com.mojang.blaze3d.vertex.BufferUploader.invalidate();
            }
        });
    }

    /** When the game's thread has not begun after {@code patience} ms the work is taken back and done here: a thread waiting for this one never would. */
    static void run(String what, BooleanSupplier here, Executor game, long patience, Runnable work) {
        if (here.getAsBoolean()) {
            work.run();
            return;
        }
        AtomicBoolean taken = new AtomicBoolean();
        CountDownLatch done = new CountDownLatch(1);
        Throwable[] thrown = new Throwable[1];
        game.execute(() -> {
            if (!taken.compareAndSet(false, true)) return;
            try {
                work.run();
            } catch (Throwable t) {
                thrown[0] = t;
            } finally {
                done.countDown();
            }
        });
        boolean interrupted = false;
        try {
            while (true) {
                try {
                    if (done.await(patience, TimeUnit.MILLISECONDS)) break;
                    if (taken.compareAndSet(false, true)) {
                        LoggerFactory.getLogger("LegacyConnector/Client").warn("The game's thread did not get to {} within {} s; it runs on {}", what, patience / 1000,
                                Thread.currentThread().getName());
                        work.run();
                        return;
                    }
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
        if (thrown[0] instanceof RuntimeException e) throw e;
        if (thrown[0] instanceof Error e) throw e;
        if (thrown[0] != null) throw new IllegalStateException(thrown[0]);
    }
}
