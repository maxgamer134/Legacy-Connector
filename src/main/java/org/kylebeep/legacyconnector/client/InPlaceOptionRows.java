package org.kylebeep.legacyconnector.client;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * {@code ScreenEvent.Init.addListener} of the mods that are translated in place. The sound settings were a fixed grid of buttons up to 1.19.2, the skin
 * settings and the first page of the controls up to 1.20.1, and a mod put its button into the next free place. They are lists that scroll today, so the
 * button becomes a row of the list, as those of the older mods do ({@link OptionRows}). The other option screens were lists before too: a button that
 * stood over one was meant to.
 */
public final class InPlaceOptionRows {
    /** The buttons that became rows here: the next one goes beside the last when that stands alone. */
    private static final Set<AbstractWidget> ROWS = Collections.newSetFromMap(new WeakHashMap<>());

    private InPlaceOptionRows() {}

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
        // before the screen's own init there is no list yet
        OptionsList list = grid && event instanceof ScreenEvent.Init.Post ? OptionRows.list(event.getScreen().children()) : null;
        if (list == null || !(listener instanceof AbstractWidget w) || !w.visible || !OptionRows.over(list, w)) {
            event.addListener(listener);
            return;
        }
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
