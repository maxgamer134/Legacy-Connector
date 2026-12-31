package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.client.ComposedSheets;
import org.kylebeep.legacyconnector.core.client.SheetArt;

/**
 * {@code textures/gui/bars.png} of 1.9 to 1.20.1: the boss bars, 182x5 each. Per colour a background and, 5 below, a progress row, 10 apart; from y 80 the
 * same for the notched overlays. 1.20.2 made them GUI sprites; mods that draw their own boss bar still blit from the sheet, so it is composed once
 * from the sprites at the old positions.
 */
public final class LegacyBossBarSheet {
    public static final ResourceLocation LOCATION = ResourceLocation.withDefaultNamespace("textures/gui/bars.png");
    private static final String[] ROWS = {"pink", "blue", "red", "green", "yellow", "purple", "white", null, "notched_6", "notched_10", "notched_12", "notched_20"};

    private LegacyBossBarSheet() {}

    /** Sprite to its y in the sheet. */
    static Map<String, Integer> layout() {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (int i = 0; i < ROWS.length; i++) {
            if (ROWS[i] == null) continue;
            out.put("boss_bar/" + ROWS[i] + "_background", i * 10);
            out.put("boss_bar/" + ROWS[i] + "_progress", i * 10 + 5);
        }
        return out;
    }

    /** Registers the sheet the first time anything binds it (render thread). */
    public static void ensure() {
        ComposedSheets.ensure(LOCATION, () -> SheetArt.compose(256, 256, 0, sheet -> layout().forEach((sprite, y) -> sheet.put(sprite, 0, y))));
    }
}
