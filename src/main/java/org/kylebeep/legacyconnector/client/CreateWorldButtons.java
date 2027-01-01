package org.kylebeep.legacyconnector.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * The nine buttons GuiCreateWorld had in 1.7.10 and 1.12.2 (ids, texts and order are the same in both) against today's create-world screen with its tabs.
 * Mods look for one of them by id or text to put their own button beside it; the old screen kept all nine in its list and hid those of the other page.
 * The old main page is the "Game" tab, the old "More World Options" page the other two.
 */
public final class CreateWorldButtons {
    /** The button between the two pages; today's screen has its tabs for it. */
    public static final int MORE = 3;

    /** id to text, in the order of the old list. */
    public static final Map<Integer, String> OLD = new LinkedHashMap<>();

    static {
        OLD.put(0, "selectWorld.create");
        OLD.put(1, "gui.cancel");
        OLD.put(2, "selectWorld.gameMode");
        OLD.put(MORE, "selectWorld.moreWorldOptions");
        OLD.put(4, "selectWorld.mapFeatures");
        OLD.put(7, "selectWorld.bonusItems");
        OLD.put(5, "selectWorld.mapType");
        OLD.put(6, "selectWorld.allowCommands");
        OLD.put(8, "selectWorld.customizeType");
    }

    private CreateWorldButtons() {
    }

    /** Today's controls that do what an old button did, by its id: those on the tab in view, and the two at the bottom. */
    public static Map<Integer, AbstractButton> controls(List<? extends GuiEventListener> children) {
        Map<Integer, AbstractButton> out = new LinkedHashMap<>();
        String label = "";
        for (GuiEventListener child : children) {
            if (child instanceof LegacyWidgets.Added) continue;
            if (child instanceof StringWidget text) label = key(text.getMessage());
            if (!(child instanceof AbstractButton button)) continue;
            // a switch shows only "ON" or "OFF": its name stands before it
            String key = button instanceof CycleButton<?> && key(button.getMessage()).matches("options\\.(on|off)") ? label : key(button.getMessage());
            if (key.equals("selectWorld.allowCommands.new")) key = "selectWorld.allowCommands";
            for (var old : OLD.entrySet()) if (old.getValue().equals(key)) out.putIfAbsent(old.getKey(), button);
        }
        return out;
    }

    /** Whether the tab in view stands for the old second page. */
    public static boolean more(Map<Integer, AbstractButton> controls) {
        return !controls.containsKey(2);
    }

    /** The old text of a button: a switch's was its name and its state. {@code say} translates as the mods do. */
    public static String text(int id, AbstractButton control, boolean more, java.util.function.Function<String, String> say) {
        if (id == MORE) return say.apply(more ? "gui.done" : OLD.get(MORE));
        if (control == null) return say.apply(OLD.get(id));
        if (control instanceof CycleButton<?> cycle && cycle.getValue() instanceof Boolean on) {
            return say.apply(OLD.get(id)) + " " + CommonComponents.optionStatus(on).getString();
        }
        return control.getMessage().getString();
    }

    /**
     * Where a button without a control of today stands ({x, y, width, height}). The one between the pages gets the room under the tab's controls with one
     * row free above it, as it had under the description of the game mode; the others keep the old place.
     */
    public static int[] place(int id, List<? extends GuiEventListener> children, int width, int height) {
        int left = width / 2 - 155, right = width / 2 + 5;
        return switch (id) {
            case 0 -> new int[] {left, height - 28, 150, 20};
            case 1 -> new int[] {right, height - 28, 150, 20};
            case 2 -> new int[] {width / 2 - 75, 115, 150, 20};
            case 4 -> new int[] {left, 100, 150, 20};
            case 5 -> new int[] {right, 100, 150, 20};
            case 6 -> new int[] {left, 151, 150, 20};
            case 7 -> new int[] {right, 151, 150, 20};
            case 8 -> new int[] {right, 120, 150, 20};
            default -> {
                int bottom = 0, foot = height;
                for (GuiEventListener child : children) {
                    if (!(child instanceof AbstractWidget w) || child instanceof LegacyWidgets.Added) continue;
                    String key = key(w.getMessage());
                    if (key.equals("selectWorld.create") || key.equals("gui.cancel")) foot = Math.min(foot, w.getY());
                    else bottom = Math.max(bottom, w.getY() + w.getHeight());
                }
                yield new int[] {width / 2 - 75, Math.max(24, Math.min(bottom + 4 + 24, foot - 20)), 150, 20};
            }
        };
    }

    /** The areas of everything today's screen shows, the name's text field and the labels too: a mod's button may cover none. */
    public static List<int[]> shown(List<? extends GuiEventListener> children) {
        List<int[]> out = new ArrayList<>();
        for (GuiEventListener child : children) {
            if (child instanceof net.minecraft.client.gui.components.tabs.TabNavigationBar tabs) {
                var bar = tabs.getRectangle();
                out.add(new int[] {bar.left(), bar.top(), bar.width(), bar.height()});
            }
            if (child instanceof AbstractWidget w && !(child instanceof LegacyWidgets.Added) && w.visible) out.add(new int[] {w.getX(), w.getY(), w.getWidth(), w.getHeight()});
        }
        return out;
    }

    /**
     * Whether one of the old nine can be pressed. The old screen wrote that for hardly any button, so what a mod switched off stayed off from page to page;
     * today's screen writes it for its controls at every change of a setting. A control can be pressed when today's screen and the mods allow it.
     */
    public static final class Enabled {
        /** The control of today's that stands for the button, also while its tab is out of view; null until one was seen. */
        private AbstractButton control;
        private boolean inView;
        /** What today's screen says of the control, and what was last written to it here. */
        private boolean own = true;
        private boolean put;
        /** What the old button said when it was last looked at, and whether a mod switched it off. */
        private boolean shown;
        private boolean off;

        public Enabled(AbstractButton control) {
            shown = true;
            standFor(control, true);
        }

        /** Another tab: {@code control} is null when the one in view has none. What the old button says now. */
        public boolean standFor(AbstractButton now, boolean enabled) {
            look(enabled);
            inView = now != null;
            if (inView && now != control) {
                control = now;
                own = put = now.active;
            }
            return shown = !off && (!inView || own);
        }

        /** The control follows the old button, and the old button today's screen. */
        public boolean follow(boolean enabled) {
            look(enabled);
            shown = !off && (!inView || own);
            if (inView) control.active = put = shown;
            return shown;
        }

        /** The old screen wrote this button's state itself: a mod's word before that is over. */
        public boolean written(boolean now) {
            off = false;
            own = now;
            return shown = now;
        }

        /** What today's screen says of the control (true as long as none was seen). */
        public boolean own() {
            read();
            return own;
        }

        /** A mod took the button out of the list. */
        public void removed() {
            read();
            if (inView) control.active = put = false;
        }

        /** Before the list is made anew, as the old screen made new buttons then: the control is as today's screen has it. */
        public void giveBack() {
            read();
            if (control != null) control.active = put = own;
        }

        private void read() {
            if (control != null && control.active != put) own = put = control.active;
        }

        private void look(boolean enabled) {
            read();
            if (enabled == shown) return;
            off = !enabled;
            if (enabled && inView) own = true; // until today's screen writes it again
        }
    }

    /** The translation key of a text, or of the name in "name: value". */
    static String key(Component text) {
        if (!(text.getContents() instanceof TranslatableContents t)) return "";
        boolean setting = t.getKey().equals("options.generic_value") && t.getArgs().length > 0 && t.getArgs()[0] instanceof Component;
        return setting ? key((Component) t.getArgs()[0]) : t.getKey();
    }
}
