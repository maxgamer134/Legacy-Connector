package legacyconnector.v1_7_10.net.minecraft.client.renderer.texture;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.client.AtlasUV;

/** An icon's place on the atlas in pixels, from the UVs the modern atlas gave it: what 1.7.10's stitcher wrote into the sprite. */
class SpriteOriginTest {
    private Dist before;

    private static void dist(Dist dist) throws ReflectiveOperationException {
        var field = FMLEnvironment.class.getDeclaredField("dist");
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var u = (sun.misc.Unsafe) unsafe.get(null);
        u.putObject(u.staticFieldBase(field), u.staticFieldOffset(field), dist);
    }

    @BeforeEach
    void client() throws ReflectiveOperationException {
        before = FMLEnvironment.dist;
        dist(Dist.CLIENT);
    }

    @AfterEach
    void putBack() throws ReflectiveOperationException {
        dist(before);
    }

    /** As a mod's own icon class: the part of another icon, worked out from the place it was told. */
    private static final class Cut extends TextureAtlasSprite {
        Cut(TextureAtlasSprite of) {
            super(of.getIconName());
        }

        void take(TextureAtlasSprite whole, int x, int w, int h) {
            copyFrom(whole);
            width = w;
            height = h;
            initSprite(256, 256, getOriginX() + x, getOriginY(), false);
        }

        float left() {
            return minU;
        }

        float right() {
            return maxU;
        }
    }

    /** The atlas's answer for a sprite: here the place of the missing texture, which it gives for every name it does not know. */
    private static void atlasSays(TextureAtlasSprite sprite, float[] uv) throws ReflectiveOperationException {
        var cached = AtlasUV.class.getDeclaredField("cachedAtlas");
        cached.setAccessible(true);
        cached.set(null, org.kylebeep.legacyconnector.core.client.StitchedAtlases.blocks());
        var generation = AtlasUV.class.getDeclaredField("generation");
        generation.setAccessible(true);
        var slot = TextureAtlasSprite.class.getDeclaredField("mcc$uvSlot");
        slot.setAccessible(true);
        slot.set(sprite, new AtlasUV.Slot(generation.getInt(null), org.kylebeep.legacyconnector.v1_7_10.client.DeepSprites.sprite(sprite.iconName), uv));
    }

    @Test
    void anIconCutOutOfAnotherLiesInsideIt() throws ReflectiveOperationException {
        var side = new TextureAtlasSprite("somemod:door_side");
        side.width = side.height = 16;
        side.initSprite(256, 256, 64, 32, false);
        var cut = new Cut(side);
        atlasSays(cut, new float[] {128 / 256F, 144 / 256F, 0, 16 / 256F, 16, 16});
        cut.take(side, 3, 3, 16);
        assertEquals(67 / 256F, cut.left());
        assertEquals(70 / 256F, cut.right());
        assertEquals(67, cut.getOriginX());
        assertEquals(32, cut.getOriginY());
    }

    @Test
    void anIconNobodyPlacedAsksTheAtlas() throws ReflectiveOperationException {
        var plain = new TextureAtlasSprite("somemod:door_side");
        atlasSays(plain, new float[] {128 / 256F, 144 / 256F, 16 / 256F, 32 / 256F, 16, 16});
        assertEquals(128, plain.getOriginX());
        assertEquals(16, plain.getOriginY());
    }

    @Test
    void theOriginIsTheFirstPixelOfTheSpan() {
        for (int x = 0; x < 1024; x += 16) {
            assertEquals(x, TextureAtlasSprite.mcc$origin(x / 1024F, (x + 16) / 1024F, 16, -1));
        }
        for (int y = 0; y < 512; y += 32) {
            assertEquals(y, TextureAtlasSprite.mcc$origin(y / 512F, (y + 32) / 512F, 32, -1));
        }
    }

    @Test
    void aSpriteThatIsNotStitchedKeepsItsOwn() {
        assertEquals(7, TextureAtlasSprite.mcc$origin(0, 0, 16, 7));
        assertEquals(7, TextureAtlasSprite.mcc$origin(0, 1, 0, 7));
    }
}
