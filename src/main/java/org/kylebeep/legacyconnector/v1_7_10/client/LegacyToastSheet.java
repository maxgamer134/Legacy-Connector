package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

/**
 * The 1.12 {@code textures/gui/toasts.png}: 160x32 toast backgrounds, advancement at y 0, recipe at 32, system at 64, tutorial at 96, the tutorial icons from (176, 0).
 * Vanilla made them GUI sprites in 1.20.2; legacy toasts (Wizardry's handbook toast) still blit from the sheet and drew the missing
 * texture, so it is composed once from the modern sprites at the old positions and registered under the old name.
 */
public final class LegacyToastSheet {
    public static final Identifier LOCATION = Identifier.withDefaultNamespace("textures/gui/toasts.png");
    /** The sprites of the four backgrounds from the top: each is the 1.12.2 row pixel for pixel. */
    static final String[] ROWS = {"advancement", "recipe", "system", "tutorial"};
    private static boolean done;

    private LegacyToastSheet() {}

    /** Registers the sheet the first time anything binds it (render thread). */
    public static void ensure() {
        if (done || !RenderSystem.isOnRenderThread()) return;
        done = true;
        try {
            NativeImage sheet = new NativeImage(NativeImage.Format.RGBA, 256, 256, true);
            for (int row = 0; row < ROWS.length; row++) put(sheet, "toast/" + ROWS[row], 0, row * 32);
            // the tutorial toasts' icons, 20x20 from (176, 0)
            String[] icons = {"movement_keys", "mouse", "tree", "recipe_book", "wooden_planks"};
            for (int i = 0; i < icons.length; i++) put(sheet, "toast/" + icons[i], 176 + i % 3 * 20, i / 3 * 20);
            put(sheet, "toast/social_interactions", 216, 20);
            put(sheet, "toast/right_click", 236, 20);
            Minecraft.getInstance().getTextureManager().register(LOCATION, new DynamicTexture(sheet));
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Gui").warn("Could not compose the legacy toasts sheet: {}", e.toString());
        }
    }

    /** Today's GUI sprite of that name, or null when this version of the game has none. */
    static NativeImage read(String sprite) {
        var resource = Minecraft.getInstance().getResourceManager().getResource(Identifier.withDefaultNamespace("textures/gui/sprites/" + sprite + ".png"));
        if (resource.isEmpty()) return null;
        try (InputStream in = resource.get().open()) {
            return NativeImage.read(in);
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    static void put(NativeImage sheet, String sprite, int x, int y) {
        Identifier file = Identifier.withDefaultNamespace("textures/gui/sprites/" + sprite + ".png");
        var resource = Minecraft.getInstance().getResourceManager().getResource(file);
        if (resource.isEmpty()) return;
        try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
            image.copyRect(sheet, 0, 0, x, y, Math.min(image.getWidth(), 256 - x), Math.min(image.getHeight(), 256 - y), false, false);
        } catch (java.io.IOException | RuntimeException e) {
            // a sprite this version of the game does not have leaves its place empty
        }
    }
}
