package org.kylebeep.legacyconnector.core.client;

import java.util.Queue;
import java.util.concurrent.FutureTask;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Two parts of the old {@code Minecraft} that mods put their own in place of. {@code mouseHelper}: the game asked it every frame it had the mouse
 * ({@code EntityRenderer.updateCameraAndRender}) and turned the player by what it answered. {@code scheduledTasks}: the game emptied it on the client thread, every
 * tick in 1.7.10 ({@code runTick}), every frame in 1.12.2 ({@code runGameLoop}); its {@code isEmpty} serves as a hook.
 */
public final class ReplacedInput {
    private static final Logger LOGGER = LoggerFactory.getLogger("LegacyConnector/Input");
    private static final java.util.Set<Class<?>> TOLD = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static boolean asking;

    private ReplacedInput() {}

    /** While the game asks, a helper that reads the mouse does not take the motion from the camera. */
    public static boolean asking() {
        return asking;
    }

    /** What the player turns by when a mod's own helper says something else than the mouse did ({yaw, pitch}, as the game counts them), else null. */
    public static double[] motion() {
        if (!LegacyMods.hasFamily("none")) return null;
        if (LegacyMods.hasFamily("1.12.2")) {
            var helper = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().mouseHelper;
            if (helper != null && helper.getClass() != legacyconnector.v1_12_2.net.minecraft.util.MouseHelper.class && ask(helper, helper::mcc$ask)) return turn(helper.deltaX, helper.deltaY);
        }
        if (LegacyMods.hasFamily("1.7.10")) {
            var helper = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$mouseHelper(null);
            if (helper != null && helper.getClass() != legacyconnector.v1_7_10.net.minecraft.util.MouseHelper.class && ask(helper, helper::mcc$ask)) return turn(helper.deltaX, helper.deltaY);
        }
        return null;
    }

    static boolean ask(Object helper, java.util.function.BooleanSupplier question) {
        asking = true;
        try {
            return question.getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            tell(helper, e);
            return false;
        } finally {
            asking = false;
        }
    }

    private static double[] turn(int deltaX, int deltaY) {
        var options = net.minecraft.client.Minecraft.getInstance().options;
        return turn(deltaX, deltaY, options.sensitivity().get(), options.invertYMouse().get());
    }

    /** The old formula; the old {@code turn} took the pitch upwards, the game's takes it downwards. */
    static double[] turn(int deltaX, int deltaY, double sensitivity, boolean invert) {
        double f = sensitivity * 0.6D + 0.2D;
        double scale = f * f * f * 8.0D;
        return new double[] {deltaX * scale, (invert ? deltaY : -deltaY) * scale};
    }

    /** Empties a mod's own queue as the game did. */
    public static void drain(Queue<FutureTask<?>> queue) {
        if (queue == null) return;
        try {
            synchronized (queue) {
                while (!queue.isEmpty()) {
                    FutureTask<?> task = queue.poll();
                    if (task == null) break;
                    task.run();
                }
            }
        } catch (RuntimeException | LinkageError e) {
            tell(queue, e);
        }
    }

    /** Drops pending work at logout without running it or uninstalling the replacement queue. */
    public static void discard(Queue<FutureTask<?>> queue) {
        if (queue == null) return;
        try {
            synchronized (queue) {
                for (FutureTask<?> task; (task = queue.poll()) != null; ) {
                    try {
                        task.cancel(false);
                    } catch (RuntimeException | LinkageError e) {
                        tell(task, e);
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            tell(queue, e);
        }
    }

    private static void tell(Object own, Throwable e) {
        if (TOLD.add(own.getClass())) LOGGER.error("{}, which a legacy mod put in the game's place, failed", own.getClass().getName(), e);
    }
}
