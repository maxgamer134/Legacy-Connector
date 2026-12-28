package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

/**
 * {@code textures/gui/bars.png} of 1.9 to 1.20.1: the boss bars, 182x5 each. Per colour a background and, 5 below, a progress row, 10 apart; from y 80 the
 * same for the notched overlays. 1.20.2 made them GUI sprites; mods that draw their own boss bar still blit from the sheet, so it is composed once
 * from the sprites at the old positions.
 */
public final class LegacyBossBarSheet {
    public static final Identifier LOCATION = Identifier.withDefaultNamespace("textures/gui/bars.png");
    private static final String[] ROWS = {"pink", "blue", "red", "green", "yellow", "purple", "white", null, "notched_6", "notched_10", "notched_12", "notched_20"};
    private static boolean done;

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
        if (done || !RenderSystem.isOnRenderThread()) return;
        done = true;
        try {
            NativeImage sheet = new NativeImage(NativeImage.Format.RGBA, 256, 256, true);
            layout().forEach((sprite, y) -> LegacyToastSheet.put(sheet, sprite, 0, y));
            Minecraft.getInstance().getTextureManager().register(LOCATION, new DynamicTexture(sheet));
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Gui").warn("Could not compose the legacy boss bar sheet: {}", e.toString());
        }
    }
}
