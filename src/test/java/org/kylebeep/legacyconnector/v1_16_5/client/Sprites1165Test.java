package org.kylebeep.legacyconnector.v1_16_5.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceMetadata;
import org.junit.jupiter.api.Test;

/** 1.16's sprite info, the contents its constructor makes, and the ticker of a sprite class that animates itself. */
class Sprites1165Test {
    private static final Identifier NAME = Identifier.parse("m:block/glow");

    /** A 1.16 sprite class: its own cycleFrames, counted. */
    static final class Own extends TextureAtlasSprite {
        int cycles;

        Own(SpriteContents contents) {
            super(Identifier.parse("minecraft:textures/atlas/blocks.png"), contents, 64, 64, 0, 0);
        }

        public void cycleFrames() {
            cycles++;
        }

        public boolean isAnimation() {
            return true;
        }
    }

    static final class Plain extends TextureAtlasSprite {
        Plain(SpriteContents contents) {
            super(Identifier.parse("minecraft:textures/atlas/blocks.png"), contents, 64, 64, 0, 0);
        }
    }

    @Test
    void anInfoIsAStitcherEntry() {
        Stitcher<SpriteInfo1165> stitcher = new Stitcher<>(256, 256, 0);
        SpriteInfo1165 info = new SpriteInfo1165(NAME, 16, 16, null);
        stitcher.registerSprite(info);
        stitcher.stitch();
        List<SpriteInfo1165> placed = new ArrayList<>();
        stitcher.gatherSprites((entry, x, y) -> placed.add(entry));
        assertEquals(List.of(info), placed);
        assertSame(AnimationMetadataSection.EMPTY, info.metadata());
    }

    @Test
    void aStillSpriteHasNoMetadata() {
        assertSame(ResourceMetadata.EMPTY, Sprites1165.metadata(AnimationMetadataSection.EMPTY));
    }

    @Test
    void theContentsReadBackAsTheInfoAndAnOwnCycleTicksTheSprite() {
        NativeImage image = new NativeImage(16, 16, false);
        SpriteContents contents = Sprites1165.contents(new SpriteInfo1165(NAME, 16, 16, AnimationMetadataSection.EMPTY), 0, image);
        try {
            Own own = new Own(contents);
            SpriteInfo1165 info = Sprites1165.info(own);
            assertEquals(NAME, info.name());
            assertEquals(16, info.width());
            assertEquals(16, info.height());

            TextureAtlasSprite.Ticker ticker = Sprites1165.legacyTicker(own, null);
            assertInstanceOf(Sprites1165.LegacyTicker.class, ticker);
            ticker.tickAndUpload();
            assertEquals(1, own.cycles);

            assertNull(Sprites1165.legacyTicker(new Plain(contents), null));
        } finally {
            contents.close();
        }
    }

    @Test
    void theMipLevelsOfOneImageStartWithIt() {
        NativeImage image = new NativeImage(16, 16, false);
        NativeImage[] levels = Sprites1165.generateMipLevels(image, 2);
        assertEquals(3, levels.length);
        assertSame(image, levels[0]);
        assertEquals(8, levels[1].getWidth());
        assertEquals(4, levels[2].getHeight());
    }

    @Test
    void theItemFramesOfASpriteAreThoseOfItsContents() {
        SpriteContents contents = Sprites1165.contents(new SpriteInfo1165(NAME, 16, 16, null), 0, new NativeImage(16, 16, false));
        TextureAtlasSprite sprite = new Plain(contents);
        net.minecraft.client.resources.model.cuboid.ItemModelGenerator generator = new net.minecraft.client.resources.model.cuboid.ItemModelGenerator();
        assertEquals(generator.processFrames(0, "layer0", contents).size(), Sprites1165.processFrames(generator, 0, "layer0", sprite).size());
    }
}
