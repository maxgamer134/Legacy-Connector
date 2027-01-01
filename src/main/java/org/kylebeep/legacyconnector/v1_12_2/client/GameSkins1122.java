package org.kylebeep.legacyconnector.v1_12_2.client;

import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.ThreadDownloadImageData;
import net.minecraft.client.renderer.texture.AbstractTexture;

/**
 * Skins the game downloads, as 1.12.2's texture manager handed them out: a {@link ThreadDownloadImageData} whose image is not there until the download is
 * done, and is there from then on, in the same object. Before, the first question took the picture of that moment for good: the default skin, when the
 * player's own was still on its way.
 */
public final class GameSkins1122 {
    private GameSkins1122() {}

    /** A texture the game downloads (its {@code HttpTexture}). */
    public interface Download {
        /** Whether the downloaded picture is there; before, the texture holds the default skin. */
        boolean legacyconnector$arrived();
    }

    private record Waiting(Skin skin, Function<AbstractTexture, BufferedImage> pixels) {}

    private static final Map<AbstractTexture, Waiting> WAITING = Collections.synchronizedMap(new WeakHashMap<>());

    /** The legacy object of a skin; null when its picture cannot be read. {@code pixels} reads what a texture holds. */
    public static ThreadDownloadImageData of(AbstractTexture texture, Function<AbstractTexture, BufferedImage> pixels) {
        return of(texture, pixels, !(texture instanceof Download download) || download.legacyconnector$arrived());
    }

    static ThreadDownloadImageData of(AbstractTexture texture, Function<AbstractTexture, BufferedImage> pixels, boolean there) {
        Skin skin = new Skin(texture);
        if (!there) {
            WAITING.put(texture, new Waiting(skin, pixels));
            return skin;
        }
        BufferedImage image = pixels.apply(texture);
        if (image == null) return null;
        skin.setBufferedImage(image);
        return skin;
    }

    /** The download of {@code texture} is on the graphics card (render thread). */
    public static void loaded(AbstractTexture texture) {
        Waiting waiting = WAITING.remove(texture);
        if (waiting == null) return;
        BufferedImage image = waiting.pixels().apply(texture);
        if (image != null) waiting.skin().setBufferedImage(image);
    }

    /** Shows the game's own texture: the default skin first, then the downloaded one. */
    private static final class Skin extends ThreadDownloadImageData {
        private final java.lang.ref.WeakReference<AbstractTexture> texture; // the key of the map above

        Skin(AbstractTexture texture) {
            super(null, null, null, null);
            this.texture = new java.lang.ref.WeakReference<>(texture);
        }

        @Override
        public int getGlTextureId() {
            AbstractTexture t = texture.get();
            return t == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread() ? 0 : t.getId();
        }

        /** The picture is the one the texture holds already. */
        @Override
        protected boolean mcc$uploads() {
            return false;
        }

        @Override
        public void deleteGlTexture() {
        }
    }
}
