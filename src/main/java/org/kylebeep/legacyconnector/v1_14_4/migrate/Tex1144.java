package org.kylebeep.legacyconnector.v1_14_4.migrate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;

/** 1.14 texture entry points 1.15 changed (forward/1.14.4/mc-calls.tsv). */
public final class Tex1144 {
    private Tex1144() {}

    /** {@code Minecraft.getTextureAtlas()}: 1.14 had one atlas, the blocks atlas (1.15 asks for an atlas by name). */
    public static TextureAtlas getTextureAtlas(Minecraft mc) {
        return mc.getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
    }

    /** {@code TextureManager.register(location, texture)}: 1.14 answered whether the texture loaded; 1.15 loads it and answers nothing. */
    public static boolean register(TextureManager manager, Identifier location, AbstractTexture texture) {
        manager.register(location, texture);
        return manager.getTexture(location, null) == texture;
    }
}
