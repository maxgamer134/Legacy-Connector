package org.kylebeep.legacyconnector.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;

/**
 * The old games' option screens were a fixed grid of buttons, and a mod put its own in the next free place of it. Today the options are the rows of a
 * list that scrolls, so such a button stood still on top of them. It becomes a row of the list here, below the game's, and scrolls with them. The video
 * settings were such a list before too: a button there was meant to stand over it.
 */
public final class OptionRows {
    /** The width of one of the two buttons of a row. */
    private static final int HALF = 150;

    private OptionRows() {}

    /** Gives every widget its place: a row of the screen's option list when it stands over that list, else {@code other}. */
    public static <W extends AbstractWidget> void place(Screen screen, List<W> widgets, Consumer<? super W> other) {
        place(grid(screen), widgets, other);
    }

    /** The list that took the place of the old grid of buttons, or null when the screen has none. */
    static OptionsList grid(Screen screen) {
        return screen instanceof VideoSettingsScreen ? null : list(screen.children());
    }

    static <W extends AbstractWidget> void place(OptionsList list, List<W> widgets, Consumer<? super W> other) {
        AbstractWidget left = null;
        for (W w : widgets) {
            if (list == null || !(w instanceof LegacyWidgets.Added a) || !a.mcc$shown() || !over(list, w)) {
                other.accept(w);
                continue;
            }
            a.mcc$inRow();
            if (!half(w)) {
                list.addSmall(w, null);
            } else if (left == null) {
                left = w;
            } else {
                list.addSmall(left, w);
                left = null;
            }
        }
        if (left != null) list.addSmall(left, null);
    }

    /** Whether the widget takes one of the two places of a row. */
    static boolean half(AbstractWidget w) {
        return w.getWidth() <= HALF;
    }

    static boolean over(OptionsList list, AbstractWidget w) {
        return ButtonPlacement.overlaps(new int[] {w.getX(), w.getY(), w.getWidth(), w.getHeight()},
                new int[] {list.getX(), list.getY(), list.getWidth(), list.getHeight()});
    }

    static OptionsList list(List<? extends GuiEventListener> children) {
        for (int i = 0; i < children.size(); i++) {
            if (children.get(i) instanceof OptionsList list) return list;
        }
        return null;
    }

    /** The mods' widgets among the rows of the list. */
    static List<LegacyWidgets.Added> added(OptionsList list) {
        if (list == null) return List.of();
        List<LegacyWidgets.Added> out = null;
        for (var row : list.children()) {
            for (var child : row.children()) {
                if (!(child instanceof LegacyWidgets.Added a)) continue;
                if (out == null) out = new ArrayList<>();
                out.add(a);
            }
        }
        return out == null ? List.of() : out;
    }
}
