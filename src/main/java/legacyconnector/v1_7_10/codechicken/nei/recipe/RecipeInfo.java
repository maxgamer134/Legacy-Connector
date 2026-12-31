package legacyconnector.v1_7_10.codechicken.nei.recipe;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.codechicken.nei.api.IOverlayHandler;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;

/** NEI's per-GUI recipe settings: which handler moves the recipes of an overlay id into a GUI, and where the GUI draws them. */
public class RecipeInfo {
    public static final Map<Class<?>, Map<String, IOverlayHandler>> overlayMap = new HashMap<>();

    public static void registerOverlayHandler(Class<? extends GuiContainer> gui, IOverlayHandler handler, String ident) {
        overlayMap.computeIfAbsent(gui, k -> new HashMap<>()).put(ident, handler);
    }

    /** NEI 1.4.7 / 1.5.2: where a GUI class's overlay puts the ghost ingredients (shown by {@code GhostRecipes} when the mod has no overlay handler). */
    public static final Map<Class<?>, Map<String, legacyconnector.v1_7_10.codechicken.nei.api.IStackPositioner>> positionerMap = new HashMap<>();

    public static void registerGuiOverlay(Class<? extends GuiContainer> gui, String ident, legacyconnector.v1_7_10.codechicken.nei.api.IStackPositioner positioner) {
        positionerMap.computeIfAbsent(gui, k -> new HashMap<>()).put(ident, positioner);
        // the first overlay of a GUI also says where its recipe area is, unless the mod said so itself
        if (positioner instanceof legacyconnector.v1_7_10.codechicken.nei.OffsetPositioner p && !offsets.containsKey(gui)) setGuiOffset(gui, p.offsetx, p.offsety);
    }

    public static legacyconnector.v1_7_10.codechicken.nei.api.IStackPositioner getStackPositioner(GuiContainer gui, String ident) {
        Map<String, legacyconnector.v1_7_10.codechicken.nei.api.IStackPositioner> map = positionerMap.get(gui == null ? null : gui.getClass());
        return map == null ? null : map.get(ident);
    }

    public static IOverlayHandler getOverlayHandler(GuiContainer gui, String ident) {
        Map<String, IOverlayHandler> map = overlayMap.get(gui == null ? null : gui.getClass());
        return map == null ? null : map.get(ident);
    }

    /** Whether an overlay handler is registered for the GUI class and handler id. */
    public static boolean hasOverlayHandler(GuiContainer gui, String ident) {
        return getOverlayHandler(gui, ident) != null;
    }

    public static boolean hasDefaultOverlay(GuiContainer gui, String ident) {
        return getStackPositioner(gui, ident) != null;
    }

    private static final Map<Class<?>, int[]> offsets = new HashMap<>();

    /** Where a GUI draws its recipe area, when it is not NEI's usual 5, 11. */
    public static void setGuiOffset(Class<? extends GuiContainer> gui, int x, int y) {
        offsets.put(gui, new int[] {x, y});
    }

    public static int[] getGuiOffset(GuiContainer gui) {
        int[] offset = gui == null ? null : offsets.get(gui.getClass());
        return offset == null ? new int[] {5, 11} : offset.clone();
    }
}
