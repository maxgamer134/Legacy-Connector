package org.kylebeep.legacyconnector.v1_16_5.client;

import java.util.Optional;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.resources.Identifier;

/**
 * The super class of a 1.16 mod's own {@code RenderState.TextureState} built with 1.16's no-argument constructor (loader
 * {@code SuperStandIn1165Pass}): a texture shard that binds nothing and names no texture, as 1.16's was ({@code super("texture", () -> {}, () -> {})}),
 * until the mod's subclass overrides its setup. It stays a {@code TextureStateShard}, so the mod's fields and render type builders take it.
 */
public class TextureStateShard1165 extends RenderStateShard.TextureStateShard {
    public TextureStateShard1165() {
        // the location is never bound: setup is overridden below (a mod's subclass binds its own texture)
        super(Identifier.withDefaultNamespace("textures/misc/white.png"), false, false);
    }

    @Override
    public void setupRenderState() {
    }

    @Override
    public void clearRenderState() {
    }

    @Override
    protected Optional<Identifier> cutoutTexture() {
        return Optional.empty();
    }
}
