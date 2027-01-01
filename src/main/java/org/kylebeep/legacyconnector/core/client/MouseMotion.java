package org.kylebeep.legacyconnector.core.client;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;

/**
 * The mouse motion old code asks for ({@code MouseHelper.mouseXYChange}, LWJGL 2's {@code Mouse.getDX}): what the mouse did since somebody asked last. The old game
 * asked on every frame it had the mouse ({@code EntityRenderer.updateCameraAndRender}), so a mod that began to ask got the motion of one frame. The modern game turns
 * the player without asking; {@link #register} asks in its place, else the mod's first question brought all the motion since its last one, minutes of it, and the view leapt.
 * LWJGL 2 also dropped what it had counted whenever the mouse was grabbed or let go ({@code Mouse.setGrabbed}); the modern game puts the pointer in the middle of the
 * window then, which is no motion ({@link #gameStartsAt}).
 */
public final class MouseMotion {
    /** One count for each family's helper and one for the old mouse library, as the mods of both families may ask in the same frame. */
    public static final MouseMotion HELPER_1710 = new MouseMotion(), HELPER_1122 = new MouseMotion(), LIBRARY = new MouseMotion();

    private double x = Double.NaN;
    private double y = Double.NaN;
    private boolean askedX;
    private boolean askedY;

    /** The pointer was put somewhere: counting starts there. */
    public void startAt(double x, double y) {
        this.x = x;
        this.y = y;
    }

    /** Counting starts where the pointer is at the next question. */
    public void forget() {
        startAt(Double.NaN, Double.NaN);
    }

    /** A mod asks: whole pixels to the right since the last question; the rest is kept for the next. */
    public int askX(double now) {
        askedX = true;
        return takeX(now);
    }

    /** A mod asks: whole pixels upwards since the last question (LWJGL 2's y axis). */
    public int askY(double now) {
        askedY = true;
        return takeY(now);
    }

    private int takeX(double now) {
        if (Double.isNaN(x)) x = now;
        int d = (int) (now - x);
        x += d;
        return d;
    }

    private int takeY(double now) {
        if (Double.isNaN(y)) y = now;
        int d = (int) (y - now);
        y -= d;
        return d;
    }

    /** The old game's own question of a frame: {right, up}, or null when a mod asked since the last one (that motion is the mod's). */
    public int[] gameAsks(double x, double y) {
        boolean mine = !askedX && !askedY;
        int right = askedX ? 0 : takeX(x), up = askedY ? 0 : takeY(y);
        askedX = askedY = false;
        return mine ? new int[] {right, up} : null;
    }

    /** The game grabbed the mouse or let it go, or takes its first position after that. */
    public static void gameStartsAt(double x, double y) {
        HELPER_1710.startAt(x, y);
        HELPER_1122.startAt(x, y);
        LIBRARY.startAt(x, y);
    }

    public static void register(IEventBus bus) {
        // the old game asked right after RenderTickEvent.START and before it drew
        bus.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) -> frame(true));
        // a free pointer counted from one frame to the next only, and the game did not ask
        bus.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> frame(false));
    }

    private static void frame(boolean grabbed) {
        var mouse = net.minecraft.client.Minecraft.getInstance().mouseHandler;
        if (mouse.isMouseGrabbed() != grabbed) return;
        double x = mouse.xpos(), y = mouse.ypos();
        int[] old = HELPER_1710.gameAsks(x, y), newer = HELPER_1122.gameAsks(x, y);
        LIBRARY.gameAsks(x, y);
        if (!grabbed) return;
        if (old != null && org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.7.10")) {
            var helper = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$mouseHelper(null);
            if (helper != null) {
                helper.deltaX = old[0];
                helper.deltaY = old[1];
            }
        }
        if (newer != null && org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.12.2")) {
            var helper = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().mouseHelper;
            if (helper != null) {
                helper.deltaX = newer[0];
                helper.deltaY = newer[1];
            }
        }
    }
}
