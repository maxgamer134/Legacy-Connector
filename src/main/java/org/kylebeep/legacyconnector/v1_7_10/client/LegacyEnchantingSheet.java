package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

/**
 * The enchanting table's sheet up to 1.20.1: the three button states (0, 166), (0, 185) and (0, 204) and the level icons in the rows 223 and
 * 239 became GUI sprites in 1.20.2. Legacy screens draw them from the sheet, so it is composed once, under a name of its own.
 */
public final class LegacyEnchantingSheet {
    static final String PATH = "textures/gui/container/enchanting_table.png";
    private static final Identifier MODERN = Identifier.withDefaultNamespace(PATH);
    private static final Identifier SHEET = Identifier.withDefaultNamespace("textures/gui/legacy_enchanting_table.png");
    private static boolean done, composed;

    private LegacyEnchantingSheet() {}

    /** The composed sheet, or the game's own when it cannot be composed. */
    public static Identifier location() {
        if (!done && RenderSystem.isOnRenderThread()) {
            done = true;
            composed = compose();
        }
        return composed ? SHEET : MODERN;
    }

    private static boolean compose() {
        NativeImage sheet = new NativeImage(NativeImage.Format.RGBA, 256, 256, true);
        try {
            put(sheet, PATH, 0, 0);
            String sprites = "textures/gui/sprites/container/enchanting_table/";
            put(sheet, sprites + "enchantment_slot.png", 0, 166);
            put(sheet, sprites + "enchantment_slot_disabled.png", 0, 185);
            put(sheet, sprites + "enchantment_slot_highlighted.png", 0, 204);
            for (int i = 0; i < 3; i++) {
                put(sheet, sprites + "level_" + (i + 1) + ".png", 16 * i, 223);
                put(sheet, sprites + "level_" + (i + 1) + "_disabled.png", 16 * i, 239);
            }
            Minecraft.getInstance().getTextureManager().register(SHEET, new DynamicTexture(sheet));
            return true;
        } catch (IOException | RuntimeException e) {
            sheet.close();
            LoggerFactory.getLogger("LegacyConnector/Gui").warn("Could not compose the legacy enchanting table sheet: {}", e.toString());
            return false;
        }
    }

    private static void put(NativeImage sheet, String path, int x, int y) throws IOException {
        var resource = Minecraft.getInstance().getResourceManager().getResourceOrThrow(Identifier.withDefaultNamespace(path));
        try (InputStream in = resource.open(); NativeImage image = NativeImage.read(in)) {
            image.copyRect(sheet, 0, 0, x, y, Math.min(image.getWidth(), 256 - x), Math.min(image.getHeight(), 256 - y), false, false);
        }
    }
}
