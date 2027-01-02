package org.kylebeep.legacyconnector.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * Buttons mods add to world creation, placed for the old layout. A mod may put its button at its old place again whenever a button of the screen is
 * pressed (the old screens rearranged themselves then), which on the modern screen is on top of another one. So before every frame each stands at
 * the free place nearest to where the mod last put it, and only on the tab that is the old first page.
 */
public final class CreateWorldButtons {
    private CreateWorldButtons() {}

    /** A legacy button's place, whatever the version: {@code {x, y, width, height}}. */
    public interface Rect {
        /** Null for a button that is not shown. */
        int[] of(Object button);

        void move(Object button, int x, int y);
    }

    /** Legacy button -> where its mod wants it and where it was put. */
    private static final Map<Object, int[][]> PLACES = new WeakHashMap<>();

    /** The place of a button that is at {@code now}: where the mod put it, unless it still stands where it was put from there. */
    public static int[] settle(Object button, int[] now, List<int[]> obstacles, int screenWidth, int screenHeight) {
        int[][] known = PLACES.get(button);
        int[] wanted = known != null && known[1][0] == now[0] && known[1][1] == now[1] ? new int[] {known[0][0], known[0][1], now[2], now[3]} : now.clone();
        int[] spot = ButtonPlacement.freeSpot(wanted, obstacles, screenWidth, screenHeight).clone();
        PLACES.put(button, new int[][] {wanted, spot});
        return spot;
    }

    /** What a mod's button keeps off: the screen's own buttons, its text boxes and their labels. */
    public static List<int[]> obstacles(List<? extends GuiEventListener> children) {
        List<int[]> out = new ArrayList<>();
        for (GuiEventListener child : children) {
            if (child instanceof LegacyWidgets.Added || !(child instanceof AbstractButton || child instanceof EditBox || child instanceof StringWidget)) continue;
            AbstractWidget w = (AbstractWidget) child;
            if (w.visible) out.add(new int[] {w.getX(), w.getY(), w.getWidth(), w.getHeight()});
        }
        return out;
    }

    /** Whether the Game tab shows: its game mode button is among the screen's widgets. */
    public static boolean onGameTab(List<? extends GuiEventListener> children) {
        for (GuiEventListener child : children) {
            if (child instanceof AbstractWidget w && !(child instanceof LegacyWidgets.Added) && isGameMode(w.getMessage())) return true;
        }
        return false;
    }

    /** "Game Mode: Creative": the setting's name is the first argument of the text. */
    static boolean isGameMode(Component text) {
        if (!(text.getContents() instanceof TranslatableContents t)) return false;
        if (t.getKey().equals("selectWorld.gameMode")) return true;
        return t.getKey().equals("options.generic_value") && t.getArgs().length > 0 && t.getArgs()[0] instanceof Component name && isGameMode(name);
    }

    /** Before a frame: the widgets of {@code view}'s buttons are shown on the Game tab and stand clear of the screen's own. */
    public static void keep(List<? extends GuiEventListener> children, Object view, Rect rect, int screenWidth, int screenHeight) {
        boolean game = onGameTab(children);
        List<int[]> taken = game ? obstacles(children) : null;
        for (GuiEventListener child : children) {
            if (!(child instanceof LegacyWidgets.Added added) || added.mcc$view() != view || !(child instanceof AbstractWidget widget)) continue;
            widget.visible = game;
            int[] now = game ? rect.of(added.mcc$button()) : null;
            if (now == null) continue;
            int[] spot = settle(added.mcc$button(), now, taken, screenWidth, screenHeight);
            rect.move(added.mcc$button(), spot[0], spot[1]);
            widget.setPosition(spot[0], spot[1]);
            taken.add(spot);
        }
    }
}
