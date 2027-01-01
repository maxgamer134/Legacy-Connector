package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A 1.20.1 core shader's blend entry is kept under the key the runtime applies on bind (1.21.1 no longer reads "blend"). */
class Shaders1201BlendTest {
    private static final String WITH_BLEND = """
            {"vertex":"mod:glow","fragment":"mod:glow","blend":{"func":"add","srcrgb":"srcalpha","dstrgb":"1-srcalpha"},"samplers":[],"uniforms":[]}""";
    private static final String WITHOUT_BLEND = """
            {"vertex":"mod:plain","fragment":"mod:plain","samplers":[],"uniforms":[]}""";

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void blendIsCopiedToTheRuntimeKey() {
        byte[] out = Shaders1201.keepBlend(bytes(WITH_BLEND));
        JsonObject o = JsonParser.parseString(new String(out, StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(o.get("blend"), o.get(Shaders1201.BLEND_KEY));
        assertEquals("mod:glow", o.get("vertex").getAsString());
        // already converted, or not an object: left alone
        assertNull(Shaders1201.keepBlend(out));
        assertNull(Shaders1201.keepBlend(bytes("[1,2]")));
        assertNull(Shaders1201.keepBlend(bytes("{not json")));
    }

    /** 1.20.1: ShaderInstance.parseBlendNode(null) is new BlendMode(), no blending; the runtime must be able to tell such a shader from a native one. */
    @Test
    void aDefinitionWithoutAnEntrySaysSo() {
        JsonObject o = JsonParser.parseString(new String(Shaders1201.keepBlend(bytes(WITHOUT_BLEND)), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(new JsonObject(), o.get(Shaders1201.BLEND_KEY));
        assertEquals("mod:plain", o.get("vertex").getAsString());
        assertEquals(false, o.has("blend"));
    }

    @Test
    void onlyCoreShaderDefinitionsAreTouched() {
        Map<String, byte[]> resources = new LinkedHashMap<>();
        resources.put("assets/mod/shaders/core/glow.json", bytes(WITH_BLEND));
        resources.put("assets/mod/shaders/core/plain.json", bytes(WITHOUT_BLEND));
        resources.put("assets/mod/shaders/post/glow.json", bytes(WITH_BLEND));
        resources.put("assets/mod/models/item/glow.json", bytes(WITH_BLEND));
        int[] changed = {0};
        Map<String, byte[]> out = Shaders1201.convertAll(resources, changed);
        assertEquals(2, changed[0]);
        assertSame(resources.get("assets/mod/shaders/post/glow.json"), out.get("assets/mod/shaders/post/glow.json"));
        assertSame(resources.get("assets/mod/models/item/glow.json"), out.get("assets/mod/models/item/glow.json"));
        assertEquals(true, new String(out.get("assets/mod/shaders/core/glow.json"), StandardCharsets.UTF_8).contains(Shaders1201.BLEND_KEY));
    }
}
