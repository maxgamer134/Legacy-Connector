package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The copies of sprites with faint texels, and the faces that are drawn with them. */
class HoledSpritesTest {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Identifier id(String path) {
        return Identifier.withDefaultNamespace(path);
    }

    /** A sprite of 2 x 2 texels; {@code colours} row by row, frame below frame. */
    private static SpriteContents texels(String name, int... colours) {
        NativeImage image = new NativeImage(2, colours.length / 2, false);
        for (int i = 0; i < colours.length; i++) image.setPixelABGR(i % 2, i / 2, colours[i]);
        return new SpriteContents(id(name), new FrameSize(2, 2), image, ResourceMetadata.EMPTY);
    }

    private static final int GLASS = 0x66FFFFFF, EDGE = 0xA3FFFFFF, FULL = 0xFF123456;

    @Test
    void onlySpritesWithFaintTexelsGetACopy() {
        SpriteContents glass = texels("glass", GLASS, EDGE, EDGE, GLASS), stone = texels("stone", FULL, FULL, FULL, FULL), other = texels("other", GLASS, GLASS, GLASS, GLASS);
        List<SpriteContents> in = List.of(glass, stone, other);
        List<SpriteContents> out = HoledSprites.withCopies(in, name -> !name.getPath().equals("other"));
        assertEquals(in, out.subList(0, 3));
        assertEquals(4, out.size());
        SpriteContents copy = out.get(3);
        assertEquals("legacyconnector:holed/minecraft/glass", copy.name().toString());
        int[] seen = {copy.getOriginalImage().getPixelABGR(0, 0), copy.getOriginalImage().getPixelABGR(1, 0)};
        assertEquals(0x00FFFFFF, seen[0], "0.4 was discarded");
        assertEquals(EDGE, seen[1], "0.64 was drawn");
        assertEquals(GLASS, glass.getOriginalImage().getPixelABGR(0, 0), "stained glass itself is not written to");
        List<SpriteContents> plain = List.of(stone);
        assertSame(plain, HoledSprites.withCopies(plain, name -> true));
    }

    @Test
    void everyFrameOfAnAnimationHasItsHoles() {
        SpriteContents copy = HoledSprites.withCopies(List.of(texels("flicker", FULL, FULL, FULL, FULL, GLASS, FULL, FULL, FULL)), name -> true).get(1);
        assertEquals(4, copy.getOriginalImage().getHeight());
        assertEquals(0, copy.getOriginalImage().getPixelABGR(0, 2) >>> 24);
    }

    @Test
    void theHolesDoNotBleedIntoTheSmallerVersions() {
        SpriteContents copy = HoledSprites.withCopies(List.of(texels("pane", GLASS, FULL, FULL, FULL), texels("plate", GLASS, GLASS, GLASS, GLASS)), name -> true).get(2);
        copy.increaseMipLevel(1);
        int small = copy.byMipLevel[1].getPixelABGR(0, 0);
        for (int shift = 0; shift < 24; shift += 8) assertTrue((small >> shift & 0xFF) <= (FULL >> shift & 0xFF), "not lighter than the texels that are drawn");
        SpriteContents plate = HoledSprites.withCopies(List.of(texels("plate", GLASS, GLASS, GLASS, GLASS)), name -> true).get(1);
        plate.increaseMipLevel(1);
        assertEquals(0, plate.byMipLevel[1].getPixelABGR(0, 0) >>> 24, "a hole stays a hole");
    }

    private static final class Sprite extends TextureAtlasSprite {
        Sprite(int x, int y) {
            super(TextureAtlas.LOCATION_BLOCKS, texels("at" + x, FULL, FULL, FULL, FULL), 16, 16, x, y);
        }
    }

    private static BakedQuad quad(TextureAtlasSprite sprite, float u0, float u1) {
        int[] data = new int[32];
        for (int i = 0; i < 4; i++) {
            data[i * 8 + 3] = -1;
            data[i * 8 + 4] = Float.floatToRawIntBits(i < 2 ? u0 : u1);
            data[i * 8 + 5] = Float.floatToRawIntBits(i % 2 == 0 ? sprite.getV0() : sprite.getV1());
        }
        return new BakedQuad(data, 7, Direction.WEST, sprite, true);
    }

    @Test
    void aFaceKeepsItsPlaceInTheCopy() {
        Sprite sprite = new Sprite(2, 4), copy = new Sprite(8, 12);
        var pair = new HoledSprites.Pair(sprite, copy);
        float middle = (sprite.getU0() + sprite.getU1()) / 2;
        BakedQuad now = pair.swap(quad(sprite, sprite.getU0(), middle));
        assertSame(copy, now.materialInfo().sprite(), "Sodium animates the sprite the face names");
        assertEquals(copy.getU0(), Float.intBitsToFloat(now.getVertices()[4]), 1e-6F);
        assertEquals((copy.getU0() + copy.getU1()) / 2, Float.intBitsToFloat(now.getVertices()[3 * 8 + 4]), 1e-6F);
        assertEquals(copy.getV1(), Float.intBitsToFloat(now.getVertices()[3 * 8 + 5]), 1e-6F);
        assertEquals(-1, now.getVertices()[3], "the vertex's own alpha stays");
        assertEquals(7, now.materialInfo().tintIndex());
        assertNull(pair.swap(quad(sprite, sprite.getU0(), 1F)), "a face across other sprites");
        assertNull(pair.swap(quad(sprite, sprite.getU1(), sprite.getU1())), "a face of one point, which is the next sprite's");
        assertSame(copy, pair.swap(quad(sprite, sprite.getU0(), sprite.getU0())).materialInfo().sprite(), "and one of this sprite's");
    }
}
