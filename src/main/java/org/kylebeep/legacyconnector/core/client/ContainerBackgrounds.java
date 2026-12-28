package org.kylebeep.legacyconnector.core.client;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The moment a screen has drawn the dark background behind itself and nothing of its own yet. Up to 1.20 Forge posted its background event there for
 * every screen; NeoForge 1.21.1 posts {@code ScreenEvent.BackgroundRendered} from {@code Screen.renderBackground} only, which container screens
 * (inventory, creative inventory, chests), books, signs and command blocks replace without posting it. For those the layer posts {@link Drawn} on the
 * game bus: a class of its own, so that only listeners of legacy mods hear it (in their priorities) and modern mods keep the events they know.
 * Once per frame and screen, however many hooks the drawing passes, and not after NeoForge's own event. Costs a null check while nobody asked for it.
 */
public final class ContainerBackgrounds {
    /** Posted for a screen NeoForge posts no background event for. */
    public static final class Drawn extends Event {
        private final Screen screen;
        private final GuiGraphicsExtractor graphics;

        public Drawn(Screen screen, GuiGraphicsExtractor graphics) {
            this.screen = screen;
            this.graphics = graphics;
        }

        public Screen getScreen() {
            return screen;
        }

        public GuiGraphicsExtractor getGuiGraphics() {
            return graphics;
        }
    }

    private static volatile IEventBus bus;
    /** The screens told about in this frame. Render thread. */
    private static final Set<Screen> TOLD = Collections.newSetFromMap(new IdentityHashMap<>());

    private ContainerBackgrounds() {}

    /** Adds a listener on the game bus. */
    public static void listen(EventPriority priority, Consumer<Drawn> listener) {
        listen(NeoForge.EVENT_BUS, priority, listener);
    }

    static synchronized void listen(IEventBus on, EventPriority priority, Consumer<Drawn> listener) {
        if (bus != on) {
            on.addListener(EventPriority.HIGHEST, false, RenderFrameEvent.Pre.class, e -> TOLD.clear());
            on.addListener(EventPriority.HIGHEST, false, ScreenEvent.BackgroundRendered.class, e -> TOLD.add(e.getScreen()));
            bus = on;
        }
        on.addListener(priority, false, Drawn.class, listener);
    }

    /** Called by the mixins and the hosted legacy screens, after the dark background and before the screen's own picture. */
    public static void drawn(Screen screen, GuiGraphicsExtractor graphics) {
        var on = bus;
        if (on != null && screen != null && graphics != null && TOLD.add(screen)) on.post(new Drawn(screen, graphics));
    }
}
