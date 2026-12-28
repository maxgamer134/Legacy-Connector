package legacyconnector.v1_20_1.net.minecraftforge.fml;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.neoforged.fml.DeferredWorkQueue;
import net.neoforged.fml.ModContainer;

/**
 * Forge 1.20.1's {@code ModLoadingStage} (NeoForge 1.21.1 reports loading issues without a stage); mods mostly pass it to {@link ModLoadingWarning}, some ask
 * the stage for its {@link #getDeferredWorkQueue() deferred work queue} (Xaero's maps enqueue their client setup there).
 */
public enum ModLoadingStage {
    ERROR, VALIDATE, CONSTRUCT, CREATE_REGISTRIES, LOAD_REGISTRIES, COMMON_SETUP, SIDED_SETUP, ENQUEUE_IMC, PROCESS_IMC, COMPLETE, GATHER, DONE;

    private final DeferredWorkQueue queue = new MainThreadQueue(name());

    /**
     * The 1.20.1 stage queue ran its work on the main thread after the parallel dispatch of that stage. NeoForge 1.21.1 has one queue per dispatch event that
     * is not reachable from here, so the stages with such an event keep their work until {@link #mcc$run} (called from that event's own queue); work for a
     * stage that is over, or for one without an event, goes to the game's main thread right away (APPROXIMATION: not the stage's order).
     */
    public DeferredWorkQueue getDeferredWorkQueue() {
        return queue;
    }

    /**
     * Runs what was enqueued for this stage, in order, and from now on runs work as it comes. Without this, work a mod's constructor enqueued waited for the
     * game's first tick, long after other mods' registry events (Crust makes its config manager there, and Special Mobs needs it while registering).
     */
    public void mcc$run() {
        ((MainThreadQueue) queue).run();
    }

    /** The stages NeoForge has an event with a work queue for. */
    private static boolean hasEvent(String stage) {
        return switch (stage) {
            case "CONSTRUCT", "COMMON_SETUP", "SIDED_SETUP", "ENQUEUE_IMC", "PROCESS_IMC", "COMPLETE" -> true;
            default -> false;
        };
    }

    private static final class MainThreadQueue extends DeferredWorkQueue {
        /** What waits for the stage's event; null once it ran, or for a stage without one. */
        private List<Runnable> waiting;

        MainThreadQueue(String name) {
            super(name);
            if (hasEvent(name)) waiting = new ArrayList<>();
        }

        void run() {
            List<Runnable> tasks;
            synchronized (this) {
                tasks = waiting;
                waiting = null;
            }
            if (tasks != null) tasks.forEach(Runnable::run);
        }

        @Override
        public CompletableFuture<Void> enqueueWork(ModContainer owner, Runnable work) {
            return enqueueWork(owner, () -> {
                work.run();
                return null;
            });
        }

        @Override
        public <T> CompletableFuture<T> enqueueWork(ModContainer owner, Supplier<T> work) {
            CompletableFuture<T> result = new CompletableFuture<>();
            Runnable task = () -> {
                try {
                    result.complete(work.get());
                } catch (Throwable t) {
                    result.completeExceptionally(t);
                    org.apache.logging.log4j.LogManager.getLogger("legacyconnector").error("Deferred work of {} failed", owner == null ? "?" : owner.getModId(), t);
                }
            };
            synchronized (this) {
                if (waiting != null) {
                    waiting.add(task);
                    return result;
                }
            }
            if (net.neoforged.fml.loading.FMLEnvironment.getDist() == net.neoforged.api.distmarker.Dist.CLIENT) ClientHolder.execute(task);
            else task.run();
            return result;
        }
    }

    /** Client-only part, loaded only when the client dist asks for it. */
    private static final class ClientHolder {
        static void execute(Runnable task) {
            var game = net.minecraft.client.Minecraft.getInstance();
            if (game == null) task.run(); // no game (unit tests)
            else game.execute(task);
        }
    }
}
