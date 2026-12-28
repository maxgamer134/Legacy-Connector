package org.kylebeep.legacyconnector.v1_13_2.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.DyeColor;
import org.slf4j.LoggerFactory;

/** 1.13.2's {@code LayeredColorMaskTexture} (banners and shields; gone in 1.14): a base picture with up to 17 masks laid over it, each in a dye's colour. */
public class ColorMaskTexture1132 extends AbstractTexture {
    private final Identifier base;
    private final List<String> masks;
    private final List<DyeColor> colors;

    public ColorMaskTexture1132(Identifier base, List<String> masks, List<DyeColor> colors) {
        this.base = base;
        this.masks = masks;
        this.colors = colors;
    }

    @Override
    public void load(ResourceManager resources) throws IOException {
        try (InputStream in = resources.open(base); NativeImage from = NativeImage.read(in);
                NativeImage out = new NativeImage(from.getWidth(), from.getHeight(), false)) {
            out.copyFrom(from);
            for (int i = 0; i < 17 && i < masks.size() && i < colors.size(); i++) {
                String path = masks.get(i);
                if (path == null) continue;
                try (InputStream maskIn = resources.open(Identifier.parse(path)); NativeImage mask = NativeImage.read(maskIn)) {
                    if (mask.getWidth() == out.getWidth() && mask.getHeight() == out.getHeight()) lay(from, mask, out, colors.get(i).getTextureDiffuseColor());
                }
            }
            TextureUtil.prepareImage(getId(), out.getWidth(), out.getHeight());
            out.upload(0, 0, 0, false);
        } catch (IOException e) {
            LoggerFactory.getLogger("legacyconnector").error("Couldn't load layered color mask image {}", base, e);
        }
    }

    /** Where the mask is not clear, its red is how strongly the base's pixel, times the colour (ARGB), covers what is there. */
    static void lay(NativeImage from, NativeImage mask, NativeImage out, int color) {
        for (int y = 0; y < mask.getHeight(); y++) {
            for (int x = 0; x < mask.getWidth(); x++) {
                int m = mask.getPixelRGBA(x, y);
                if ((m & 0xFF000000) != 0) out.blendPixel(x, y, (m & 0xFF) << 24 | tint(from.getPixelRGBA(x, y), color));
            }
        }
    }

    /** An ABGR pixel times an RGB colour, without alpha. */
    static int tint(int pixel, int color) {
        int red = (pixel & 0xFF) * (color >> 16 & 0xFF) / 255;
        int green = (pixel >> 8 & 0xFF) * (color >> 8 & 0xFF) / 255;
        int blue = (pixel >> 16 & 0xFF) * (color & 0xFF) / 255;
        return blue << 16 | green << 8 | red;
    }
}
