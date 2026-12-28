package org.kylebeep.legacyconnector.v1_18_2.client;

import java.util.Set;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

/**
 * Forge 1.18.2's {@code TextureStitchEvent.Pre} (forge-classes.tsv of stage B). 1.19.3 made atlases read their sprites from {@code atlases/*.json}
 * sources, so there is no stitch to join: {@link Client1182} posts this while the client resources (re)load, before the atlases read their
 * sources, and turns the sprites a mod adds into {@code single} sources of the layer's generated pack.
 */
public class TextureStitchPre1182 extends Event implements IModBusEvent {
    private final TextureAtlas atlas;
    private final Set<Identifier> sprites;

    public TextureStitchPre1182(TextureAtlas atlas, Set<Identifier> sprites) {
        this.atlas = atlas;
        this.sprites = sprites;
        STITCHING.put(atlas, sprites);
    }

    /** The sprite set of the last stitch event per atlas, for {@link #registerSprite}. */
    private static final java.util.Map<TextureAtlas, Set<Identifier>> STITCHING = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** 1.13's {@code textureMap.registerSprite(resourceManager, location)}, called in the stitch event's handler: the event's {@link #addSprite}. */
    public static void registerSprite(TextureAtlas atlas, net.minecraft.server.packs.resources.ResourceManager manager, Identifier sprite) {
        Set<Identifier> sprites = STITCHING.get(atlas);
        if (sprites != null) sprites.add(sprite);
    }

    public TextureAtlas getAtlas() {
        return atlas;
    }

    /** Adds a sprite (a texture path without {@code textures/} and {@code .png}) to the atlas; false when it was added already. */
    public boolean addSprite(Identifier sprite) {
        return sprites.add(sprite);
    }
}
