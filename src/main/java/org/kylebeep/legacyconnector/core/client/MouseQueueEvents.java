package org.kylebeep.legacyconnector.core.client;

import legacyconnector.v1_7_10.org.lwjgl.input.Mouse;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Fills {@link MouseQueue#GAME} from the game's screen events and hands waiting events to the open screen the way the game does. */
public final class MouseQueueEvents {
    private MouseQueueEvents() {}

    public static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseButtonPressed.Pre e) -> {
            double x = e.getMouseX(), y = e.getMouseY();
            int button = e.getButton();
            if (arrived(button, true, 0, screen -> {
                screen.afterMouseAction();
                if (ClientHooks.onScreenMouseClickedPre(screen, x, y, button)) return;
                ClientHooks.onScreenMouseClickedPost(screen, x, y, button, screen.mouseClicked(x, y, button));
            }, "mouseClicked event handler")) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseButtonReleased.Pre e) -> {
            double x = e.getMouseX(), y = e.getMouseY();
            int button = e.getButton();
            if (arrived(button, false, 0, screen -> {
                if (ClientHooks.onScreenMouseReleasedPre(screen, x, y, button)) return;
                ClientHooks.onScreenMouseReleasedPost(screen, x, y, button, screen.mouseReleased(x, y, button));
            }, "mouseReleased event handler")) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseScrolled.Pre e) -> {
            double x = e.getMouseX(), y = e.getMouseY(), dx = e.getScrollDeltaX(), dy = e.getScrollDeltaY();
            int wheel = (int) Math.round(dy * 120.0D);
            if (wheel == 0) return;
            if (arrived(-1, false, wheel, screen -> {
                var handler = Minecraft.getInstance().mouseHandler;
                if (!ClientHooks.onScreenMouseScrollPre(handler, screen, dx, dy) && !screen.mouseScrolled(x, y, dx, dy)) {
                    ClientHooks.onScreenMouseScrollPost(handler, screen, dx, dy);
                }
                screen.afterMouseAction();
            }, "mouseScrolled event handler")) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGHEST, (RenderFrameEvent.Pre e) -> Mouse.mcc$beginFrame()); // LWJGL 2 polled the mouse once a frame
        // after the mods' handlers of the tick's start, before the screen's tick: where the old game's screen took its input
        bus.addListener(EventPriority.LOWEST, (ClientTickEvent.Pre e) -> MouseQueue.GAME.tick(Minecraft.getInstance().screen));
        bus.addListener(EventPriority.HIGHEST, true, ScreenEvent.Render.Pre.class, e -> MouseQueue.GAME.beginDrawing());
        bus.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Post e) -> MouseQueue.GAME.endDrawing());
        bus.addListener(EventPriority.HIGHEST, (RenderFrameEvent.Post e) -> MouseQueue.GAME.endDrawing()); // a cancelled draw has no Post
    }

    private static boolean arrived(int button, boolean pressed, int wheel, java.util.function.Consumer<Screen> hand, String what) {
        return MouseQueue.GAME.arrived(new MouseQueue.Event(Mouse.getX(), Mouse.getY(), button, pressed, wheel, () -> {
            Screen screen = Minecraft.getInstance().screen; // the one open now, as the old game's loop asked for each event
            if (screen != null) Screen.wrapScreenError(() -> hand.accept(screen), what, screen.getClass().getCanonicalName());
        }));
    }
}
