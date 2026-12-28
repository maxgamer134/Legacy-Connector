package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.ITextureObject;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager;
import net.minecraft.resources.Identifier;

/**
 * What 1.7.10's {@code TextureManager.bindTexture} left in its map for a location it had not seen: the texture, loaded. Legacy code reads it
 * back with {@code getTexture(location).getGlTextureId()} (shader uniforms, raw GL binds); the id is the modern texture's, loaded on first use.
 */
public final class ModernTextureObject implements ITextureObject {
    private final Identifier modern;

    public ModernTextureObject(Identifier modern) {
        this.modern = modern;
    }

    @Override
    public void loadTexture(IResourceManager manager) {
        // the modern texture manager loads it
    }

    @Override
    public int getGlTextureId() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.getTextureManager() == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return 0;
        return mc.getTextureManager().getTexture(modern).getId();
    }
}
