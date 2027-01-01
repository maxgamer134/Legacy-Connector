package org.kylebeep.legacyconnector.compat.fusion;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.junit.jupiter.api.Test;

/** The biome tint of a texture: the member shapes of Fusion 1.2 and 1.3 and of Sodium 0.8, as stand-ins with the same names. */
class FusionQuadTintTest {
    private static final String MOD = "com.supermartijn642.fusion.", SODIUM = "net.caffeinemc.mods.sodium.";

    public interface BaseTextureData {
        enum QuadTinting { BIOME_GRASS }

        QuadTinting getTinting();
    }

    public interface TextureInstance<X> {
        X getCustomData();
    }

    public static class QuadTintingHelper {
        static Object askedState, askedLevel, askedPos;

        public static int getColor(BaseTextureData.QuadTinting tinting, String state, String level, String pos) {
            askedState = state;
            askedLevel = level;
            askedPos = pos;
            return 0xFF80FF40;
        }
    }

    public static class SpriteHelper13 {
        static Object custom;

        public static TextureInstance<?> getTextureInstance(Object sprite) {
            return custom == null ? null : () -> custom;
        }

        public static TextureInstance<?> getTextureInstance(Object type, Object sprite) {
            throw new AssertionError("the overload for one texture type");
        }
    }

    public static class SpriteHelper12 {}

    public static class BaseTextureSprite {
        public BaseTextureData data() {
            return () -> BaseTextureData.QuadTinting.BIOME_GRASS;
        }
    }

    public static class SpriteFinderCache {
        public static String forBlockAtlas() {
            return "finder";
        }
    }

    public static class ColorMixer {
        public static int mulComponentWise(int a, int b) {
            int out = 0;
            for (int shift = 0; shift < 32; shift += 8) out |= ((a >>> shift & 255) * (b >>> shift & 255) / 255) << shift;
            return out;
        }
    }

    /** Sodium keeps the block in the superclass of both renderers. */
    static class AbstractRenderer {
        protected String level = "level", state = "state", pos = "pos";
    }

    static class Renderer extends AbstractRenderer {}

    static class QuadView {
        final int[] colors = {-1, -1, 0xFF808080, -1};

        public int color(int vertex) {
            return colors[vertex];
        }
    }

    static class MutableQuad extends QuadView {
        Object askedFinder;

        public TextureAtlasSprite sprite(String finder) {
            askedFinder = finder;
            return null;
        }

        public MutableQuad color(int vertex, int color) {
            colors[vertex] = color;
            return this;
        }
    }

    private static final Map<String, Class<?>> COMMON = Map.of(MOD + "texture.QuadTintingHelper", QuadTintingHelper.class,
            MOD + "texture.types.base.BaseTextureSprite", BaseTextureSprite.class,
            SODIUM + "client.render.texture.SpriteFinderCache", SpriteFinderCache.class, SODIUM + "api.util.ColorMixer", ColorMixer.class);

    private static FusionQuadTint.Types with(Class<?> spriteHelper) {
        return name -> name.equals(MOD + "api.texture.SpriteHelper") ? spriteHelper : COMMON.get(name);
    }

    @Test
    void version12AsksTheSpriteItself() throws Exception {
        var mod = FusionQuadTint.Tinting.of(with(SpriteHelper12.class));
        assertSame(BaseTextureData.QuadTinting.BIOME_GRASS, mod.of(new BaseTextureSprite()));
        assertNull(mod.of(new Object()), "a sprite of another mod");
        assertNull(mod.of((Object) null));
    }

    @Test
    void version13AsksTheTextureInstance() throws Exception {
        var mod = FusionQuadTint.Tinting.of(with(SpriteHelper13.class));
        try {
            SpriteHelper13.custom = (BaseTextureData) () -> BaseTextureData.QuadTinting.BIOME_GRASS;
            assertSame(BaseTextureData.QuadTinting.BIOME_GRASS, mod.of("sprite"));
            SpriteHelper13.custom = (BaseTextureData) () -> null;
            assertNull(mod.of("sprite"), "a texture without a tinting");
            SpriteHelper13.custom = "data of another texture type";
            assertNull(mod.of("sprite"));
        } finally {
            SpriteHelper13.custom = null;
        }
        assertNull(mod.of("sprite"), "not a texture of the mod");
    }

    @Test
    void aBuildWithoutTintedTexturesIsLeftAlone() throws Exception {
        assertNull(FusionQuadTint.Tinting.of(name -> null));
    }

    @Test
    void theModsColourIsMultipliedIntoTheQuad() throws Exception {
        var types = with(SpriteHelper13.class);
        var quad = new MutableQuad();
        var renderer = new Renderer();
        var access = new FusionQuadTint.Quads(Renderer.class, MutableQuad.class, types);
        assertNull(access.sprite(quad));
        assertSame("finder", quad.askedFinder);
        // the stand-in quad has no sprite: a real one cannot be made without an atlas
        assertFalse(FusionQuadTint.tint(FusionQuadTint.Tinting.of(types), access, renderer, quad));
        assertArrayEquals(new int[] {-1, -1, 0xFF808080, -1}, quad.colors, "an untinted quad stays Sodium's");
        FusionQuadTint.color(FusionQuadTint.Tinting.of(types), BaseTextureData.QuadTinting.BIOME_GRASS, access, renderer, quad);
        assertArrayEquals(new int[] {0xFF80FF40, 0xFF80FF40, 0xFF408020, 0xFF80FF40}, quad.colors);
        assertTrue(QuadTintingHelper.askedState == "state" && QuadTintingHelper.askedLevel == "level" && QuadTintingHelper.askedPos == "pos");
    }

    @Test
    void embeddiumGetsFourColoursInItsOwnOrder() throws Exception {
        var mod = FusionQuadTint.Tinting.of(with(SpriteHelper12.class));
        int[] colors = {1, 2, 3, 4};
        assertFalse(FusionQuadTint.colors(mod, new Object(), "state", "level", "pos", colors), "a sprite of another mod");
        assertArrayEquals(new int[] {1, 2, 3, 4}, colors, "is left to Embeddium");
        assertTrue(FusionQuadTint.colors(mod, new BaseTextureSprite(), "state", "level", "pos", colors));
        assertArrayEquals(new int[] {0xFF40FF80, 0xFF40FF80, 0xFF40FF80, 0xFF40FF80}, colors, "red and blue the other way round");
        assertTrue(QuadTintingHelper.askedState == "state" && QuadTintingHelper.askedLevel == "level" && QuadTintingHelper.askedPos == "pos");
    }
}
