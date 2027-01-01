package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.awt.image.BufferedImage;
import java.util.function.Function;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.HttpTexture;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A skin asked for while it is still on its way: 1.12.2's object got the picture when it came, and never held the default skin as the player's own. */
class GameSkins1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Object image(Object skin) throws ReflectiveOperationException {
        var f = legacyconnector.v1_12_2.net.minecraft.client.renderer.ThreadDownloadImageData.class.getDeclaredField("bufferedImage");
        f.setAccessible(true);
        return f.get(skin);
    }

    private static HttpTexture texture() {
        return new HttpTexture(null, "nowhere", ResourceLocation.withDefaultNamespace("missingno"), true, null);
    }

    @Test
    void thePictureComesWithTheDownload() throws ReflectiveOperationException {
        BufferedImage fallback = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB), own = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        BufferedImage[] holds = {fallback};
        Function<AbstractTexture, BufferedImage> pixels = t -> holds[0];
        HttpTexture texture = texture();
        var skin = GameSkins1122.of(texture, pixels, false);
        assertNull(image(skin), "not there yet; the default skin is not the player's");
        GameSkins1122.loaded(texture()); // another one's
        assertNull(image(skin));
        holds[0] = own;
        GameSkins1122.loaded(texture);
        assertSame(own, image(skin), "in the object the mod has");
    }

    /** The texture as the mixin makes it. */
    private static final class Downloading extends HttpTexture implements GameSkins1122.Download {
        boolean arrived;

        Downloading() {
            super(null, "nowhere", ResourceLocation.withDefaultNamespace("missingno"), true, null);
        }

        @Override
        public boolean legacyconnector$arrived() {
            return arrived;
        }
    }

    @Test
    void theTextureSaysWhetherItsPictureIsThere() throws ReflectiveOperationException {
        BufferedImage picture = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Downloading texture = new Downloading();
        assertNull(image(GameSkins1122.of(texture, t -> picture)));
        texture.arrived = true;
        assertSame(picture, image(GameSkins1122.of(texture, t -> picture)));
    }

    @Test
    void aSkinThatIsThereIsReadAtOnce() throws ReflectiveOperationException {
        BufferedImage own = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        assertSame(own, image(GameSkins1122.of(texture(), t -> own, true)));
        assertEquals(null, GameSkins1122.of(texture(), t -> null, true), "a picture that cannot be read");
    }
}
