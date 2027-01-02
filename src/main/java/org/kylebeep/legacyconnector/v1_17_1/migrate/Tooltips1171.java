package org.kylebeep.legacyconnector.v1_17_1.migrate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureManager;

/** What a 1.17 tooltip component's {@code renderImage} was handed and 1.18 dropped. */
public final class Tooltips1171 {
    private Tooltips1171() {}

    public static TextureManager textureManager() {
        return Minecraft.getInstance().getTextureManager();
    }
}
