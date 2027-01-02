package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** The category of an old sounds.json is kept for the volume slider; an event that named none was under master. */
class SoundCategoriesTest {
    @Test
    void keptAndMasterWhereNoneIsNamed() {
        var out = JsonParser.parseString(new String(LegacyResourceConverter.convertSounds("""
                {"Boom": {"category": "hostile", "replace": true, "sounds": ["boom"]}, "hum": {"sounds": ["hum"]}}""".getBytes(StandardCharsets.UTF_8), "amod"),
                StandardCharsets.UTF_8)).getAsJsonObject();
        var boom = out.getAsJsonObject("boom");
        assertEquals("hostile", boom.get("legacy_category").getAsString());
        assertEquals(true, boom.get("replace").getAsBoolean());
        assertFalse(boom.has("category"));
        assertEquals("amod:boom", boom.getAsJsonArray("sounds").get(0).getAsString());
        assertEquals("master", out.getAsJsonObject("hum").get("legacy_category").getAsString());
    }
}
