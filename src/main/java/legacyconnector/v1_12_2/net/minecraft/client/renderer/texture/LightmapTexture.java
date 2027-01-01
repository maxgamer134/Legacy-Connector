package legacyconnector.v1_12_2.net.minecraft.client.renderer.texture;

import org.kylebeep.legacyconnector.core.client.LightmapColours;

/**
 * {@code EntityRenderer.lightmapTexture}: the texture is the one the game lights the world with, so a mod that binds its id for its own drawing gets the
 * light of now. {@link #getTextureData} are its colours, kept current; {@link #updateDynamicTexture} shows what a mod wrote there until the game works
 * out its next lightmap.
 */
public final class LightmapTexture extends DynamicTexture {
    public LightmapTexture() {
        super(16, 16);
        LightmapColours.keep(getTextureData());
    }

    @Override
    public int getGlTextureId() {
        return glTextureId = LightmapColours.textureId();
    }

    @Override
    public void updateDynamicTexture() {
        LightmapColours.show(getTextureData());
        if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$boundById(getGlTextureId()); // it stays bound, as after TextureUtil.uploadTexture
        }
    }

    /** The game's texture is not a mod's to free. */
    @Override
    public void deleteGlTexture() {
    }
}
