package org.kylebeep.legacyconnector.v1_7_10.client;

import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.client.ComposedSheets;
import org.kylebeep.legacyconnector.core.client.SheetArt;

/**
 * The legacy {@code textures/gui/container/creative_inventory/tabs.png}: the tab shapes of the creative screen, 28x32 each, columns 0-6 at
 * x = 28 * column, top tabs unselected at y 0 and selected at y 32, bottom tabs at 64 and 96, the scroll bar handle at (232, 0) and disabled at (244, 0). Vanilla made them GUI sprites in 1.20.2;
 * mods still draw their own tabs from the sheet (the Galacticraft inventory tab API, shipped by Techguns, drew no tab background), so it is
 * composed once from the modern sprites at the old positions and registered under the old name.
 */
public final class LegacyCreativeTabs {
    public static final ResourceLocation LOCATION = ResourceLocation.withDefaultNamespace("textures/gui/container/creative_inventory/tabs.png");

    private LegacyCreativeTabs() {}

    /** Registers the sheet the first time anything binds it (render thread). */
    public static void ensure() {
        ComposedSheets.ensure(LOCATION, () -> SheetArt.compose(256, 256, 0, sheet -> {
            String[] rows = {"tab_top_unselected_", "tab_top_selected_", "tab_bottom_unselected_", "tab_bottom_selected_"};
            for (int row = 0; row < rows.length; row++) {
                // the modern tabs are 26 wide, the legacy cells 28: the sprite sits at the cell's left edge, as the modern screen draws it
                for (int column = 0; column < 7; column++) put(sheet, "container/creative_inventory/" + rows[row] + (column + 1), column * 28, row * 32);
            }
            // the scroll bar handle, enabled and disabled (12x15): mods' own scroll bars draw from here too (a storage terminal's grid)
            put(sheet, "container/creative_inventory/scroller", 232, 0);
            put(sheet, "container/creative_inventory/scroller_disabled", 244, 0);
        }));
    }

    private static void put(SheetArt sheet, String sprite, int x, int y) {
        sheet.put(sprite, x, y, 28, 32);
    }
}
