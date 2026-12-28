package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.util.List;
import legacyconnector.v1_20_1.net.minecraftforge.client.MinecraftForgeClient;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** 1.14's and 1.15's {@code LayeredTexture} (a horse's coat): the images drawn over one another; the first gives the size, null names are left out. */
public class LegacyLayeredTexture1152 extends AbstractTexture {
    public final List<String> layerPaths;

    public LegacyLayeredTexture1152(String... paths) {
        layerPaths = new java.util.ArrayList<>(java.util.Arrays.asList(paths));
        if (layerPaths.isEmpty()) throw new IllegalStateException("Layered texture with no layers.");
    }

    @Override
    public void load(ResourceManager resources) throws IOException {
        NativeImage base = null;
        try {
            for (String path : layerPaths) {
                if (path == null) continue;
                NativeImage layer = MinecraftForgeClient.getImageLayer(Identifier.parse(path), resources);
                if (base == null) {
                    base = layer;
                    continue;
                }
                try (layer) {
                    for (int y = 0; y < Math.min(base.getHeight(), layer.getHeight()); y++) {
                        for (int x = 0; x < Math.min(base.getWidth(), layer.getWidth()); x++) base.blendPixel(x, y, layer.getPixelABGR(x, y));
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            if (base != null) base.close();
            throw e;
        }
        if (base == null) return;
        NativeImage image = base;
        if (RenderSystem.isOnRenderThreadOrInit()) upload(image);
        else RenderSystem.recordRenderCall(() -> upload(image));
    }

    private void upload(NativeImage image) {
        TextureUtil.prepareImage(getId(), image.getWidth(), image.getHeight());
        image.upload(0, 0, 0, true);
    }
}
