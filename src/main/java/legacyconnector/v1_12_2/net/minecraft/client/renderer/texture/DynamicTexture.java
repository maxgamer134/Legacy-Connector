package legacyconnector.v1_12_2.net.minecraft.client.renderer.texture;

import java.awt.image.BufferedImage;
import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;

/**
 * A texture the mod draws into an ARGB array ({@link #getTextureData()}) and uploads with {@link #updateDynamicTexture()}. Backed by a
 * modern dynamic texture, which is what binding its location (see {@link TextureManager#getDynamicTextureLocation}) shows.
 */
public class DynamicTexture extends AbstractTexture {
    private final int[] dynamicTextureData;
    private final int width;
    private final int height;
    private net.minecraft.client.renderer.texture.DynamicTexture modern;

    public DynamicTexture(BufferedImage bufferedImage) {
        this(bufferedImage.getWidth(), bufferedImage.getHeight());
        bufferedImage.getRGB(0, 0, bufferedImage.getWidth(), bufferedImage.getHeight(), dynamicTextureData, 0, bufferedImage.getWidth());
        updateDynamicTexture();
    }

    public DynamicTexture(int textureWidth, int textureHeight) {
        width = textureWidth;
        height = textureHeight;
        dynamicTextureData = new int[textureWidth * textureHeight];
    }

    @Override
    public void loadTexture(IResourceManager resourceManager) throws IOException {
    }

    /** The modern texture, created on first use. */
    public synchronized org.kylebeep.legacyconnector.core.client.PatientDynamicTexture mcc$modern() {
        if (modern == null) modern = org.kylebeep.legacyconnector.core.client.PatientDynamicTexture.of(width, height, dynamicTextureData);
        return (org.kylebeep.legacyconnector.core.client.PatientDynamicTexture) modern;
    }

    /** Copies the ARGB array into the modern texture and uploads it (on the render thread; later when called elsewhere). */
    public void updateDynamicTexture() {
        if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(this::updateDynamicTexture);
            return;
        }
        var texture = mcc$modern();
        if (!texture.draw()) return;
        texture.show();
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyTextureFilters.uploaded(texture);
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$boundById(texture.getId()); // it stays bound, as after TextureUtil.uploadTexture
    }

    public int[] getTextureData() {
        return dynamicTextureData;
    }

    @Override
    public int getGlTextureId() {
        return com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread() ? mcc$modern().getId() : 0;
    }

    @Override
    public void deleteGlTexture() {
        net.minecraft.client.renderer.texture.DynamicTexture m;
        synchronized (this) {
            m = modern;
            modern = null;
        }
        // always through the render queue: whatever was queued for the texture before still finds it
        if (m != null) com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(m::close);
    }
}
