package org.kylepitcock.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Before 1.13 an animation's frames were squares as wide as the image; a {@code width}/{@code height} in the .mcmeta was ignored. 1.21 reads
 * them as the frame size in pixels, so a jar that wrote frame counts there ({@code "width":1,"height":5}) got 1x5 pixel frames.
 */
class SquareAnimationFramesTest {
    private static final String META =
            "{\"animation\":{\"width\":1,\"height\":5,\"frametime\":1,\"frames\":[{\"index\":0,\"time\":64},{\"index\":1,\"time\":2}]}}";

    private static JsonObject animation(LegacyResourceConverter converter) {
        converter.accept("assets/mod/textures/items/bees/drone.outline.png.mcmeta", META.getBytes(StandardCharsets.UTF_8));
        byte[] out = converter.finish().get("assets/mod/textures/items/bees/drone.outline.png.mcmeta");
        return JsonParser.parseString(new String(out, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("animation");
    }

    @Test
    void legacyJarsDropTheFrameSize() {
        JsonObject anim = animation(new LegacyResourceConverter().squareAnimationFrames(true));
        assertFalse(anim.has("width"));
        assertFalse(anim.has("height"));
        assertEquals(1, anim.get("frametime").getAsInt());
        assertEquals(2, anim.getAsJsonArray("frames").size(), "the frame order and times stay");
    }

    @Test
    void modernJarsKeepIt() {
        JsonObject anim = animation(new LegacyResourceConverter());
        assertTrue(anim.has("width"));
        assertEquals(5, anim.get("height").getAsInt());
    }
}
