package org.kylebeep.legacyconnector.vb1_7_3.client;

import java.util.HashMap;
import java.util.Map;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.vb1_7_3.RawGlB173;

/**
 * Textures a Beta mod made itself ({@code glGenTextures} + {@code glTexImage2D}: a minimap's map image) and drew inside a captured
 * frame: the capture names them by location and carries a pixel snapshot ({@link RawGlB173#snapshot}); here, on the render thread, the
 * newest snapshot becomes a native dynamic texture under that location before a quad samples it.
 */
final class RawTexturesClientB173 {
    private static final Map<Identifier, Long> UPLOADED = new HashMap<>();
    private static final Map<Identifier, DynamicTexture> TEXTURES = new HashMap<>();

    private RawTexturesClientB173() {}

    /** False when the location is a raw texture this client has no pixels for (a remote frame): the quad is then left out. */
    static boolean prepare(Identifier location) {
        if (!RawGlB173.isRaw(location)) return true;
        RawGlB173.Snapshot snapshot = RawGlB173.snapshot(location);
        if (snapshot == null) return false;
        Long uploaded = UPLOADED.get(location);
        if (uploaded != null && uploaded == snapshot.version()) return true;
        DynamicTexture texture = TEXTURES.get(location);
        NativeImage pixels = texture == null ? null : texture.getPixels();
        if (pixels == null || pixels.getWidth() != snapshot.width() || pixels.getHeight() != snapshot.height()) {
            pixels = new NativeImage(snapshot.width(), snapshot.height(), true);
            texture = new DynamicTexture(pixels);
            Minecraft.getInstance().getTextureManager().register(location, texture);
            TEXTURES.put(location, texture);
        }
        int[] argb = snapshot.argb();
        for (int y = 0; y < snapshot.height(); y++) {
            for (int x = 0; x < snapshot.width(); x++) {
                int c = argb[y * snapshot.width() + x];
                pixels.setPixelRGBA(x, y, (c & 0xFF00FF00) | ((c >> 16) & 0xFF) | ((c & 0xFF) << 16));
            }
        }
        texture.upload();
        UPLOADED.put(location, snapshot.version());
        return true;
    }
}
