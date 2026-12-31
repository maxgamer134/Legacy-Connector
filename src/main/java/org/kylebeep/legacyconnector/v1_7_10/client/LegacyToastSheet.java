package org.kylebeep.legacyconnector.v1_7_10.client;

import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.client.ComposedSheets;
import org.kylebeep.legacyconnector.core.client.SheetArt;

/**
 * The 1.12 {@code textures/gui/toasts.png}: 160x32 toast backgrounds, advancement at y 0, recipe at 32, system at 64, tutorial at 96, the tutorial icons from (176, 0).
 * Vanilla made them GUI sprites in 1.20.2; legacy toasts (Wizardry's handbook toast) still blit from the sheet and drew the missing
 * texture, so it is composed once from the modern sprites at the old positions and registered under the old name.
 */
public final class LegacyToastSheet {
    public static final ResourceLocation LOCATION = ResourceLocation.withDefaultNamespace("textures/gui/toasts.png");
    /** The sprites of the four backgrounds from the top: each is the 1.12.2 row pixel for pixel. */
    static final String[] ROWS = {"advancement", "recipe", "system", "tutorial"};

    private LegacyToastSheet() {}

    /** Registers the sheet the first time anything binds it (render thread). */
    public static void ensure() {
        ComposedSheets.ensure(LOCATION, () -> SheetArt.compose(256, 256, 0, sheet -> {
            for (int row = 0; row < ROWS.length; row++) sheet.put("toast/" + ROWS[row], 0, row * 32);
            // the tutorial toasts' icons, 20x20 from (176, 0)
            String[] icons = {"movement_keys", "mouse", "tree", "recipe_book", "wooden_planks"};
            for (int i = 0; i < icons.length; i++) sheet.put("toast/" + icons[i], 176 + i % 3 * 20, i / 3 * 20);
            sheet.put("toast/social_interactions", 216, 20);
            sheet.put("toast/right_click", 236, 20);
        }));
    }
}
