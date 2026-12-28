package org.kylebeep.legacyconnector.compat.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.api.gui.handlers.IScreenHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.vb1_7_3.client.InventoryRecipeAreaB173;
import org.kylebeep.legacyconnector.vb1_7_3.client.OriginalInventoryScreenB173;

/**
 * JEI's "show recipes" hotspot of the player inventory is fixed at the vanilla crafting arrow. When an original inventory layout moves
 * the crafting grid, the screen's reported corner is shifted so the hotspot lands on the layout's arrow; the right and bottom edges stay. Every other
 * inventory reports its own corner and size, as JEI's own container handler would.
 */
@JeiPlugin
public final class LegacyInventoryJeiPlugin implements IModPlugin {
    @Override
    public Identifier getPluginUid() {
        return Identifier.fromNamespaceAndPath("legacyconnector", "inventory_layout");
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        // a hosted legacy JEI (1.18.2 JEI 9) loads this plugin too, but its IGuiProperties names the methods getGuiLeft()...: the properties below
        // would fail there (AbstractMethodError), and Beta layouts never run beside it; it keeps its own container handler
        if (!modernApi()) return;
        registration.addGuiScreenHandler(InventoryScreen.class, (IScreenHandler<InventoryScreen>) screen -> {
            // JEI asks the handler of the exact screen class and takes its answer: null would mean "no properties", and JEI then hides its
            // ingredient list beside every survival inventory. An inventory without a moved crafting grid answers the screen's own corner and size.
            if (!placed(screen)) return null;
            int[] shift = shiftOf(screen);
            int left = screen.getGuiLeft() + shift[0], top = screen.getGuiTop() + shift[1];
            int right = screen.getGuiLeft() + screen.getXSize(), bottom = screen.getGuiTop() + screen.getYSize();
            return new IGuiProperties() {
                @Override public Class<? extends net.minecraft.client.gui.screens.Screen> screenClass() { return screen.getClass(); }
                @Override public int guiLeft() { return left; }
                @Override public int guiTop() { return top; }
                @Override public int guiXSize() { return right - left; }
                @Override public int guiYSize() { return bottom - top; }
                @Override public int screenWidth() { return screen.width; }
                @Override public int screenHeight() { return screen.height; }
            };
        });
    }

    /**
     * Whether the screen has its size. JEI asks as soon as a screen is about to open, before it is laid out, and JEI's own handler has no properties then:
     * a width of 0 is an error to it (one for each of its two overlays, whenever the inventory opened).
     */
    static boolean placed(net.minecraft.client.gui.screens.Screen screen) {
        return screen.width > 0 && screen.height > 0;
    }

    private static boolean modernApi() {
        try {
            IGuiProperties.class.getMethod("guiLeft");
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /** How far an original inventory layout moved the crafting arrow; none for the vanilla layout. */
    private static int[] shiftOf(InventoryScreen screen) {
        if (OriginalInventoryScreenB173.original(screen) == null) return new int[2];
        var slots = screen.getMenu().slots;
        if (slots.size() < 5) return new int[2];
        int[][] grid = new int[4][];
        for (int i = 0; i < 4; i++) grid[i] = new int[] {slots.get(1 + i).x, slots.get(1 + i).y};
        return InventoryRecipeAreaB173.shift(grid, new int[] {slots.get(0).x, slots.get(0).y});
    }
}
