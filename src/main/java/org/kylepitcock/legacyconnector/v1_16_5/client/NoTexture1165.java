package org.kylepitcock.legacyconnector.v1_16_5.client;

import java.util.Optional;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.resources.ResourceLocation;

/**
 * 1.16's "no texture" shard: {@code new RenderState.TextureState()} and the {@code NO_TEXTURE} constant were a {@code TextureState} that bound nothing.
 * 1.17's {@code NO_TEXTURE} is an {@code EmptyTextureStateShard}, which a field or variable typed {@code TextureStateShard} cannot hold, so this is a
 * {@code TextureStateShard} whose setup and clear do nothing and which names no texture.
 */
public final class NoTexture1165 extends RenderStateShard.TextureStateShard {
    /** The one instance: the shard has no state. */
    public static final NoTexture1165 INSTANCE = new NoTexture1165();

    private NoTexture1165() {
        // the location is never bound: setup is overridden below
        super(ResourceLocation.withDefaultNamespace("textures/misc/white.png"), false, false);
    }

    /** {@code new TextureState()} and {@code RenderState.NO_TEXTURE} of 1.16. */
    public static RenderStateShard.TextureStateShard noTexture() {
        return INSTANCE;
    }

    @Override
    public void setupRenderState() {
    }

    @Override
    public void clearRenderState() {
    }

    @Override
    protected Optional<ResourceLocation> cutoutTexture() {
        return Optional.empty();
    }

    @Override
    public String toString() {
        return "TextureStateShard[NO_TEXTURE]";
    }
}
