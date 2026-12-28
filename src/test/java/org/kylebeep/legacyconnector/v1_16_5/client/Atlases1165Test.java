package org.kylebeep.legacyconnector.v1_16_5.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceMetadata;
import org.junit.jupiter.api.Test;

/** A 1.16 mod's own atlas: its stitcher calls, its sheet data and Forge 36's sprite dependencies. */
class Atlases1165Test {
    private static final Identifier ATLAS = Identifier.parse("m:textures/atlas/rings.png");

    static class Sprite extends TextureAtlasSprite {
        Sprite(Identifier name) {
            super(ATLAS, new SpriteContents(name, new FrameSize(16, 16), new NativeImage(16, 16, false), ResourceMetadata.EMPTY), 64, 64, 0, 0);
        }
    }

    static final class Needy extends Sprite {
        Needy() {
            super(Identifier.parse("m:block/needy"));
        }

        public Collection<Identifier> getDependencies() {
            return List.of(Identifier.parse("m:block/base"));
        }
    }

    @Test
    void theOldLoaderGetsTheAtlasSizeAndThePlace() {
        Stitcher<SpriteInfo1165> stitcher = new Stitcher<>(256, 256, 0);
        SpriteInfo1165 info = new SpriteInfo1165(Identifier.parse("m:block/ring"), 16, 32, null);
        Atlases1165.registerSprite(stitcher, info);
        Atlases1165.registerSprite(stitcher, Atlases1165.missingInfo());
        stitcher.stitch();
        List<String> placed = new ArrayList<>();
        Atlases1165.gatherSprites(stitcher, (i, w, h, x, y) -> placed.add(i.name() + " " + w + "x" + h));
        int w = stitcher.getWidth(), h = stitcher.getHeight();
        assertEquals(2, placed.size());
        assertEquals(true, placed.contains("m:block/ring " + w + "x" + h));
        assertSame(Atlases1165.missingInfo(), Atlases1165.missingInfo());
    }

    @Test
    void theSheetDataNamesItsSpritesAndTheMissingOne() {
        Sprite ring = new Sprite(Identifier.parse("m:block/ring"));
        Sprite missing = new Sprite(MissingTextureAtlasSprite.getLocation());
        List<TextureAtlasSprite> sprites = List.of(ring, missing);
        Map<Identifier, TextureAtlasSprite> regions = Atlases1165.regions(sprites);
        assertSame(ring, regions.get(Identifier.parse("m:block/ring")));
        assertSame(missing, Atlases1165.missingOf(sprites));
        assertEquals(true, Atlases1165.ready().isDone());
    }

    @Test
    void onlyASpriteThatNamesDependenciesHasThem() {
        assertEquals(List.of(Identifier.parse("m:block/base")), List.copyOf(Atlases1165.getDependencies(new Needy())));
        assertEquals(List.of(), List.copyOf(Atlases1165.getDependencies(new Sprite(Identifier.parse("m:block/plain")))));
    }
}
