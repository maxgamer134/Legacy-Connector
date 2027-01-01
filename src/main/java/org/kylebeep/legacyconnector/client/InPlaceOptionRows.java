package org.kylebeep.legacyconnector.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * {@code ScreenEvent.Init.addListener} of the mods that are translated in place. The sound settings were a fixed grid of buttons up to 1.19.2, the skin
 * settings and the first page of the controls up to 1.20.1, and a mod put its button into the next free place. They are lists that scroll today, so the
 * button becomes a row of the list, as those of the older mods do ({@link OptionRows}). The other option screens were lists before too: a button that
 * stood over one was meant to.
 *
 * <p>A mod that listens to {@code ScreenEvent.Init} itself is called before the screen makes its list and after it, and adds its button both times. The first
 * was under the second then and took the clicks: it becomes the row, and the second is left out.
 */
public final class InPlaceOptionRows {
    /** The buttons that became rows here: the next one goes beside the last when that stands alone. */
    private static final Set<AbstractWidget> ROWS = Collections.newSetFromMap(new WeakHashMap<>());

    /** A button added before its screen had a list, and where the mod had put it: a row moves it. */
    private record Early(AbstractWidget widget, String text, int x, int y, int width, int height) {
        static Early of(AbstractWidget w) {
            return new Early(w, w.getMessage().getString(), w.getX(), w.getY(), w.getWidth(), w.getHeight());
        }

        boolean same(AbstractWidget w) {
            return w.getClass() == widget.getClass() && w.getX() == x && w.getY() == y && w.getWidth() == width && w.getHeight() == height
                    && w.getMessage().getString().equals(text);
        }
    }

    /** What came before the list, for each screen: forgotten when the screen is made anew. */
    private static final Map<Screen, List<Early>> EARLY = new WeakHashMap<>();

    private InPlaceOptionRows() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ScreenEvent.Init.Pre.class, e -> EARLY.remove(e.getScreen()));
        // before any mod adds more, so that the rows keep the order of the buttons
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ScreenEvent.Init.Post.class, InPlaceOptionRows::listMade);
    }

    /** The screen has its list now: what stood ready for it goes in. */
    static void listMade(ScreenEvent.Init.Post event) {
        List<Early> early = EARLY.get(event.getScreen());
        if (early == null) return;
        OptionsList list = OptionRows.list(event.getScreen().children());
        early.removeIf(e -> !fits(list, e.widget));
        for (Early e : early) {
            event.removeListener(e.widget);
            row(list, e.widget);
        }
    }

    /** Called by a mod for 1.19.2 or before. */
    public static void addUpTo1192(ScreenEvent.Init event, GuiEventListener listener) {
        add(event, listener, event.getScreen() instanceof SoundOptionsScreen || gridUpTo1201(event.getScreen()));
    }

    /** Called by a mod for 1.20.1. */
    public static void addUpTo1201(ScreenEvent.Init event, GuiEventListener listener) {
        add(event, listener, gridUpTo1201(event.getScreen()));
    }

    private static boolean gridUpTo1201(Screen screen) {
        return screen instanceof SkinCustomizationScreen || screen instanceof ControlsScreen;
    }

    private static void add(ScreenEvent.Init event, GuiEventListener listener, boolean grid) {
        if (!grid || !(listener instanceof AbstractWidget w)) {
            event.addListener(listener);
            return;
        }
        if (!(event instanceof ScreenEvent.Init.Post)) {
            // before the screen's own init there is no list yet
            event.addListener(w);
            EARLY.computeIfAbsent(event.getScreen(), s -> new ArrayList<>()).add(Early.of(w));
            return;
        }
        for (Early early : EARLY.getOrDefault(event.getScreen(), List.of())) if (early.same(w)) return;
        OptionsList list = OptionRows.list(event.getScreen().children());
        if (fits(list, w)) row(list, w);
        else event.addListener(w);
    }

    private static boolean fits(OptionsList list, AbstractWidget w) {
        return list != null && w.visible && OptionRows.over(list, w);
    }

    private static void row(OptionsList list, AbstractWidget w) {
        AbstractWidget left = OptionRows.half(w) ? alone(list) : null;
        if (left == null) {
            list.addSmall(w, null);
        } else {
            list.children().remove(list.children().size() - 1);
            list.addSmall(left, w);
        }
        ROWS.add(w);
    }

    /** The button of a mod that has the last row to itself and leaves room beside it, or null. */
    private static AbstractWidget alone(OptionsList list) {
        if (list.children().isEmpty()) return null;
        List<? extends GuiEventListener> last = list.children().get(list.children().size() - 1).children();
        return last.size() == 1 && last.get(0) instanceof AbstractWidget w && OptionRows.half(w) && ROWS.contains(w) ? w : null;
    }
}
