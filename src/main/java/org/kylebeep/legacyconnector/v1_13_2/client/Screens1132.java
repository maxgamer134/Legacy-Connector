package org.kylebeep.legacyconnector.v1_13_2.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;

/** Screens and their lists: members 1.14 dropped (forward stage Y0, forward/1.13.2/mc-calls.tsv names each). Client only. */
public final class Screens1132 {
    private static final Map<Object, List<Object>> LABELS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Object, String> TITLES = Collections.synchronizedMap(new WeakHashMap<>());

    private Screens1132() {}

    /** {@code GuiScreen.labels}: only what a mod puts in, the game's screens left it empty. */
    public static List<Object> labels(Object screen) {
        return LABELS.computeIfAbsent(screen, s -> new ArrayList<>());
    }

    public static void setLabels(Object screen, List<Object> labels) {
        LABELS.put(screen, labels);
    }

    /** {@code GuiControls.screenTitle}: what the mod wrote there, else the screen's title. */
    public static String title(Object screen) {
        String set = TITLES.get(screen);
        return set != null ? set : ((Screen) screen).getTitle().getString();
    }

    public static void setTitle(Object screen, String title) {
        TITLES.put(screen, title);
    }

    /** {@code GuiListWorldSelection.getSelectedWorld()}, null when none is. */
    public static WorldSelectionList.WorldListEntry selectedWorld(WorldSelectionList list) {
        return list.getSelectedOpt().orElse(null);
    }

    /** {@code GuiSlot.getAmountScrolled()}. */
    public static int scrolled(AbstractSelectionList<?> list) {
        return (int) list.getScrollAmount();
    }

    /** Forge 25's {@code DrawBlockHighlightEvent.getPlayer()}: whose view is drawn. */
    public static Player highlightPlayer(RenderHighlightEvent event) {
        return event.getCamera().getEntity() instanceof Player player ? player : Minecraft.getInstance().player;
    }

    /** Forge 25's and 28's {@code DrawBlockHighlightEvent.getSubID()}, always 0. */
    public static int highlightPart(RenderHighlightEvent event) {
        return 0;
    }
}
