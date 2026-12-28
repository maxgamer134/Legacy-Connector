package org.kylebeep.legacyconnector.v1_14_4.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BannerPattern;

/**
 * 1.14's {@code BannerTextures}: one texture per combination of patterns, composed on the CPU, for mods that draw a banner or shield face themselves. 1.15
 * draws every pattern as a layer of its own and removed it.
 */
public final class BannerTextures1144 {
    public static final TextureCache BANNER_CACHE = new TextureCache("banner_", Identifier.withDefaultNamespace("textures/entity/banner_base.png"),
            "textures/entity/banner/");
    public static final TextureCache SHIELD_CACHE = new TextureCache("shield_", Identifier.withDefaultNamespace("textures/entity/shield_base.png"),
            "textures/entity/shield/");
    public static final Identifier NO_PATTERN_SHIELD = Identifier.withDefaultNamespace("textures/entity/shield_base_nopattern.png");
    public static final Identifier DEFAULT_PATTERN_BANNER = Identifier.withDefaultNamespace("textures/entity/banner/base.png");

    private static final int LIMIT = 256; // 1.14's
    private static int created;

    private BannerTextures1144() {}

    /** One kind of face; the least recently used texture makes room for a new one. */
    public static class TextureCache {
        private final Map<String, Identifier> cache = new LinkedHashMap<>(16, 0.75F, true);
        private final String prefix;
        private final Identifier base;
        private final String folder;

        public TextureCache(String prefix, Identifier base, String folder) {
            this.prefix = prefix;
            this.base = base;
            this.folder = folder;
        }

        /** The texture of these layers, or null for an empty hash; {@code patterns} and {@code colors} start with the base layer. */
        public Identifier getTextureLocation(String hash, List<BannerPattern> patterns, List<DyeColor> colors) {
            if (hash == null || hash.isEmpty()) return null;
            Identifier known = cache.get(hash);
            if (known != null) return known;
            var textures = Minecraft.getInstance().getTextureManager();
            if (cache.size() >= LIMIT) {
                var oldest = cache.entrySet().iterator();
                textures.release(oldest.next().getValue());
                oldest.remove();
            }
            Identifier location = Identifier.fromNamespaceAndPath("legacyconnector", "dynamic/" + prefix + created++);
            textures.register(location, new Layered(base, folder, List.copyOf(patterns), List.copyOf(colors)));
            cache.put(hash, location);
            return location;
        }
    }

    /** Composed whenever the game (re)loads its textures, from the resource packs of that moment. */
    private static final class Layered extends AbstractTexture {
        private final Identifier base;
        private final String folder;
        private final List<BannerPattern> patterns;
        private final List<DyeColor> colors;

        Layered(Identifier base, String folder, List<BannerPattern> patterns, List<DyeColor> colors) {
            this.base = base;
            this.folder = folder;
            this.patterns = patterns;
            this.colors = colors;
        }

        private static NativeImage read(ResourceManager resources, Identifier location) throws IOException {
            try (var in = resources.open(location)) {
                return NativeImage.read(in);
            }
        }

        @Override
        public void load(ResourceManager resources) throws IOException {
            NativeImage image = read(resources, base);
            try {
                for (int i = 0; i < patterns.size() && i < colors.size(); i++) {
                    Identifier pattern = patterns.get(i).assetId().withPath(path -> folder + path + ".png");
                    try (NativeImage layer = read(resources, pattern)) {
                        blend(image, layer, colors.get(i).getTextureDiffuseColor());
                    } catch (IOException missing) {
                        // a pattern without a texture for this face leaves the layers below it visible
                    }
                }
            } catch (RuntimeException | Error e) {
                image.close();
                throw e;
            }
            if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThreadOrInit()) upload(image);
            else com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(() -> upload(image));
        }

        private void upload(NativeImage image) {
            TextureUtil.prepareImage(getId(), image.getWidth(), image.getHeight());
            image.upload(0, 0, 0, true);
        }

        private static void blend(NativeImage image, NativeImage layer, int argb) {
            if (layer.getWidth() != image.getWidth() || layer.getHeight() != image.getHeight()) return; // as 1.14 did
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) image.setPixelRGBA(x, y, blended(image.getPixelRGBA(x, y), layer.getPixelRGBA(x, y), argb));
            }
        }
    }

    /** {@code layer} (its grey is the cloth's shading, its alpha the pattern) in the dye's colour over {@code under}; pixels are ABGR, the dye ARGB. */
    static int blended(int under, int layer, int argb) {
        int alpha = layer >>> 24;
        if (alpha == 0) return under;
        int out = Math.max(alpha, under >>> 24) << 24;
        for (int shift = 0; shift < 24; shift += 8) {
            int dyed = (layer >> shift & 255) * (argb >> 16 - shift & 255) / 255;
            out |= (dyed * alpha + (under >> shift & 255) * (255 - alpha)) / 255 << shift;
        }
        return out;
    }
}
