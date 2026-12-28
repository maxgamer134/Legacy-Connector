package org.kylebeep.legacyconnector.v1_19_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceMetadata;
import org.junit.jupiter.api.Test;

/** The old arguments of a sprite's constructor come back from its contents. */
class SpriteConstruction1192Test {
    @Test
    void theContentsGiveTheInfoAndTheImage() {
        Identifier name = Identifier.parse("test:block/copycat");
        try (NativeImage image = new NativeImage(16, 32, false)) {
            SpriteContents contents = new SpriteContents(name, new FrameSize(16, 16), image, ResourceMetadata.EMPTY);
            var info = SpriteConstruction1192.info(contents);
            assertEquals(name, info.name());
            assertEquals(16, info.width());
            assertEquals(16, info.height());
            assertEquals(name, SpriteConstruction1192.info1165(contents).name());
            assertSame(image, SpriteConstruction1192.image(contents));
        }
    }
}
