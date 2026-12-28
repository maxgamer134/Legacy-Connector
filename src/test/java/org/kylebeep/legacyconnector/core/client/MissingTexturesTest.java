package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class MissingTexturesTest {
    @Test
    void namesWhatWasAskedForOnceAndNotTheMissingTextureItself() {
        Identifier atlas = Identifier.withDefaultNamespace("textures/atlas/chest.png");
        MissingTextures.watch();
        MissingTextures.sprite(atlas, Identifier.parse("a:chest/ghost"));
        MissingTextures.sprite(atlas, Identifier.parse("a:chest/ghost"));
        MissingTextures.sprite(atlas, MissingTextureAtlasSprite.getLocation());
        assertEquals(Set.of("a:chest/ghost in minecraft:textures/atlas/chest.png"), MissingTextures.take());
        assertEquals(Set.of(), MissingTextures.take());
        MissingTextures.stop();
    }
}
