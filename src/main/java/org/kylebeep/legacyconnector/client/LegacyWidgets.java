package org.kylebeep.legacyconnector.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

/**
 * Widgets that legacy mods add to the game's own screens (an InitGuiEvent button, such as an inventory tab beside the player inventory).
 * Recipe viewers (JEI, EMI) are told about them as exclusion areas, so their item panels do not draw over a tab that sticks out of a
 * screen's background, as NEI kept clear of 1.7.10's.
 */
public final class LegacyWidgets {
    private LegacyWidgets() {
    }

    /** The legacy views (one per old version with mods) whose screen had nothing to draw before its last frame; render thread only. */
    private static final java.util.Set<Object> EMPTIED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /** A widget standing for a legacy mod's button. */
    public interface Added {
        /** Whether the legacy button is shown now. */
        boolean mcc$shown();

        /** The legacy button. */
        Object mcc$button();

        /** The legacy view of the screen whose button list holds it. */
        Object mcc$view();

        /** From now on the button is where its row of an option list puts the widget, no longer the other way round ({@link OptionRows}). */
        void mcc$inRow();
    }

    /**
     * Before every frame: the widgets of a screen follow the button list of its legacy view. The old games drew and clicked whatever that list held at
     * the time, so a mod may add its buttons from a tick handler once the screen is open, and take them out again, with no init event at all.
     *
     * @param widgetOf the widget for a legacy button that has none, or null for one that needs none (the screen's own)
     */
    public static void follow(Screen screen, Object view, List<?> buttons, java.util.function.Function<Object, AbstractWidget> widgetOf) {
        // a screen that emptied its lists may make its widgets anew when it is drawn and finds none (JourneyMap's map): it gets one frame for that
        if (!screen.renderables.isEmpty()) EMPTIED.remove(view);
        else if (EMPTIED.add(view)) return;
        follow(screen.children, screen.renderables, screen.narratables, OptionRows.grid(screen), view, buttons, widgetOf);
    }

    static void follow(List<GuiEventListener> children, List<net.minecraft.client.gui.components.Renderable> renderables,
            List<net.minecraft.client.gui.narration.NarratableEntry> narratables, net.minecraft.client.gui.components.OptionsList grid, Object view, List<?> buttons,
            java.util.function.Function<Object, AbstractWidget> widgetOf) {
        for (int i = children.size() - 1; i >= 0; i--) {
            GuiEventListener child = children.get(i);
            if (!(child instanceof Added a) || a.mcc$view() != view || holds(buttons, a.mcc$button())) continue;
            children.remove(i);
            renderables.remove(child);
            narratables.remove(child);
        }
        List<Added> rows = OptionRows.added(OptionRows.list(children));
        for (Added a : rows) {
            // a row stays in its list, empty while its button is out of the view's
            if (a.mcc$view() == view && a instanceof AbstractWidget w) w.visible = holds(buttons, a.mcc$button());
        }
        List<AbstractWidget> late = null;
        for (int i = 0; i < buttons.size(); i++) {
            Object button = buttons.get(i);
            if (button == null || hasWidget(children, view, button) || hasWidget(rows, view, button)) continue;
            AbstractWidget made = widgetOf.apply(button);
            if (made == null) continue;
            if (late == null) late = new ArrayList<>();
            late.add(made);
        }
        if (late == null) return;
        OptionRows.place(grid, late, made -> {
            children.add(made);
            renderables.add(made);
            narratables.add(made);
        });
    }

    private static boolean holds(List<?> buttons, Object button) {
        for (int i = 0; i < buttons.size(); i++) {
            if (buttons.get(i) == button) return true;
        }
        return false;
    }

    private static boolean hasWidget(List<?> children, Object view, Object button) {
        for (int i = 0; i < children.size(); i++) {
            if (children.get(i) instanceof Added a && a.mcc$view() == view && a.mcc$button() == button) return true;
        }
        return false;
    }

    /** The areas (x, y, width, height) of the legacy widgets currently shown on a screen. */
    public static List<int[]> areas(Screen screen) {
        List<int[]> out = new ArrayList<>();
        if (screen == null) return out;
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractWidget w && child instanceof Added a && a.mcc$shown() && w.getWidth() > 0 && w.getHeight() > 0) {
                out.add(new int[] {w.getX(), w.getY(), w.getWidth(), w.getHeight()});
            }
        }
        return out;
    }
}
