package org.kylebeep.legacyconnector.fabric.v1_19_2;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

/** Fabric API's {@code ClientSpriteRegistryCallback}: a mod names sprites an atlas has to hold. Gone since 1.19.3, whose atlases are data ({@link SpriteEvents1192}). */
@FunctionalInterface
public interface LegacySpriteRegistryCallback {
    Event<LegacySpriteRegistryCallback> EVENT = event(Identifier.withDefaultNamespace("textures/atlas/blocks.png"));

    void registerSprites(TextureAtlas atlas, LegacySpriteRegistry registry);

    static Event<LegacySpriteRegistryCallback> event(Identifier atlas) {
        return SpriteEvents1192.of(atlas);
    }

    static void registerBlockAtlas(LegacySpriteRegistryCallback callback) {
        event(TextureAtlas.LOCATION_BLOCKS).register(callback);
    }
}
