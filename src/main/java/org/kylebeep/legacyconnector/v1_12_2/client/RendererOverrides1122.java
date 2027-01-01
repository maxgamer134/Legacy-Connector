package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer;
import org.slf4j.LoggerFactory;

/**
 * A mod's subclass in {@code Minecraft.entityRenderer}. 1.12.2's {@code runGameLoop} called its {@code updateCameraAndRender} for every frame, in a world and
 * in a menu, that called {@code renderWorld}, and that {@code getMouseOver}; the modern game draws and picks with its own classes. Here each override runs around
 * the modern step it stood for, which is its {@code super} call: what the mod sets up before {@code super} holds while the game draws, and what it undoes after
 * is undone after. A step whose override never reaches {@code super} is still done once, behind it: the vanilla code such a mod copied draws nothing here.
 * <p>
 * The frame is wrapped from the outside, so whoever draws the world inside it (the game or a performance mod's renderer) makes no difference. Without such a
 * subclass each step is one read of a field. (1.7.10's counterpart: {@code LegacyRendererOverrides}.)
 */
public final class RendererOverrides1122 {
    /** The steps, each with the modern code waiting for its {@code super} call. */
    private static final int FRAME = 0, WORLD = 1, PICK = 2;
    private static final int MAX_FAILURES = 5;

    private static volatile EntityRenderer mods;
    private static final Runnable[] WAITING = new Runnable[3];
    private static final boolean[] RUNNING = new boolean[3];
    private static final int[] FAILURES = new int[3];
    /** Whether the running {@code getMouseOver} override wrote a target of its own. */
    private static boolean targeted;

    private RendererOverrides1122() {}

    /** {@code Minecraft.entityRenderer} was written. */
    public static void replaced(EntityRenderer value) {
        mods = value == null || value.getClass() == EntityRenderer.class ? null : value;
    }

    /** One frame of the game ({@code GameRenderer.render}). */
    public static void frame(float partialTicks, long nanoTime, Runnable modern) {
        run(FRAME, renderer -> renderer.updateCameraAndRender(partialTicks, nanoTime), modern);
    }

    /** The world of a frame ({@code GameRenderer.renderLevel}); a second view a mod draws in between is no part of it. */
    public static void world(float partialTicks, long nanoTime, Runnable modern) {
        org.kylebeep.legacyconnector.client.SecondWorldView.frameWorld(() -> worldOf(partialTicks, nanoTime, modern));
    }

    /** A mod's {@code updateCameraAndRender} runs and has not reached its {@code super} call: the modern frame is still to come, over whatever it draws now. */
    public static boolean beforeFrame() {
        return RUNNING[FRAME] && WAITING[FRAME] != null;
    }

    private static void worldOf(float partialTicks, long nanoTime, Runnable modern) {
        if (mods == null || !RUNNING[FRAME]) modern.run();
        else run(WORLD, renderer -> renderer.renderWorld(partialTicks, nanoTime), modern);
    }

    /** The search for what the crosshair is on ({@code GameRenderer.pick}). */
    public static void pick(float partialTicks, Runnable modern) {
        run(PICK, renderer -> renderer.getMouseOver(partialTicks), modern);
    }

    /** A mod wrote {@code Minecraft.objectMouseOver}: its own search found something. */
    public static void targeted() {
        targeted = true;
    }

    private static void run(int step, Consumer<EntityRenderer> override, Runnable modern) {
        EntityRenderer renderer = mods;
        if (renderer == null || RUNNING[step] || FAILURES[step] >= MAX_FAILURES) {
            modern.run();
            return;
        }
        boolean[] done = new boolean[1];
        Throwable[] gameFailed = new Throwable[1];
        RUNNING[step] = true;
        if (step == PICK) targeted = false;
        WAITING[step] = () -> {
            done[0] = true;
            try {
                modern.run();
            } catch (RuntimeException | Error e) {
                gameFailed[0] = e;
                throw e;
            }
        };
        try {
            override.accept(renderer);
        } catch (RuntimeException | LinkageError e) {
            if (e == gameFailed[0]) throw e; // the game's own drawing failed: the game's to handle
            FAILURES[step]++;
            LoggerFactory.getLogger("LegacyConnector/Render1122").warn("A mod's EntityRenderer failed: {}", renderer.getClass().getName(), e);
        } finally {
            WAITING[step] = null;
            RUNNING[step] = false;
        }
        if (!done[0] && !(step == PICK && targeted)) modern.run();
    }

    /** The shim's {@code updateCameraAndRender}: the modern frame, when a mod's override of it is running. */
    public static void superFrame() {
        proceed(FRAME);
    }

    /** The shim's {@code renderWorld}: the world of the frame being drawn; false when it is called for a view of the mod's own. */
    public static boolean superWorld() {
        return proceed(WORLD);
    }

    /** The shim's {@code getMouseOver}: the modern search, when a mod's override of it is running. */
    public static boolean superPick() {
        return proceed(PICK);
    }

    private static boolean proceed(int step) {
        Runnable modern = WAITING[step];
        if (modern == null) return false;
        WAITING[step] = null; // once: a second call is a view of the mod's own
        modern.run();
        return true;
    }
}
