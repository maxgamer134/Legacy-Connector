package org.kylebeep.legacyconnector.v1_7_10.client;

import java.io.File;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipFile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.LoggerFactory;

/** The pictures the {@code logoFile} of mods' metadata names, for FML's mod list. */
public final class ModLogos {
    private ModLogos() {}

    private record Logo(ResourceLocation texture, int width, int height) {}

    private static final Map<String, Logo> LOADED = new HashMap<>();
    private static final Logo NONE = new Logo(null, 0, 0);

    /** Draws the logo at (x, y), at most 200 by 65 as FML did; the height it takes up, 0 without a logo or a screen being drawn. */
    public static int draw(File jar, String file, int x, int y) {
        var gui = RenderContext.gui();
        if (gui == null || jar == null) return 0;
        Logo logo = LOADED.computeIfAbsent(jar.getPath() + "!" + file, key -> load(jar, file));
        if (logo.texture() == null) return 0;
        double scale = Math.max(1.0, Math.max(logo.width() / 200.0, logo.height() / 65.0));
        gui.flush();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        gui.blit(logo.texture(), x, y, (int) (logo.width() / scale), (int) (logo.height() / scale), 0.0F, 0.0F, logo.width(), logo.height(), logo.width(), logo.height());
        return 65;
    }

    private static Logo load(File jar, String file) {
        String name = file.startsWith("/") ? file.substring(1) : file;
        if (!jar.isFile()) return NONE;
        try (ZipFile zip = new ZipFile(jar)) {
            var entry = zip.getEntry(name);
            if (entry == null) return NONE;
            try (InputStream in = zip.getInputStream(entry)) {
                var image = com.mojang.blaze3d.platform.NativeImage.read(in);
                var texture = Minecraft.getInstance().getTextureManager().register("legacyconnector_logo", new DynamicTexture(image));
                return new Logo(texture, image.getWidth(), image.getHeight());
            }
        } catch (java.io.IOException | RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Gui").warn("The logo {} of {} could not be read: {}", file, jar.getName(), e.toString());
            return NONE;
        }
    }
}
