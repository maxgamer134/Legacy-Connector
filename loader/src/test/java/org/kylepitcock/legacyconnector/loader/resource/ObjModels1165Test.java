package org.kylepitcock.legacyconnector.loader.resource;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hand-written model files shaped like those of Forge 1.16.5 jars that use Forge 36's OBJ loader. */
class ObjModels1165Test {
    private static JsonObject json(byte[] data) {
        return JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void forge36OptionsGetNeoForgesNamesAndTheOldShadingDefault() {
        byte[] out = ObjModels1165.convert("""
                {"loader": "forge:obj", "model": "m:models/block/pipe.obj", "flip-v": true, "detectCullableFaces": false,
                 "materialLibraryOverride": "m:models/block/pipe_alt.mtl", "textures": {"particle": "m:block/pipe"}}""".getBytes(StandardCharsets.UTF_8));
        JsonObject m = json(out);
        assertTrue(m.get("flip_v").getAsBoolean());
        assertFalse(m.get("automatic_culling").getAsBoolean());
        assertEquals("m:models/block/pipe_alt.mtl", m.get("mtl_override").getAsString());
        assertFalse(m.get("shade_quads").getAsBoolean());   // Forge 36's diffuseLighting defaulted to false, NeoForge's shade_quads to true
        assertFalse(m.has("flip-v"));
        assertEquals("m:block/pipe", m.getAsJsonObject("textures").get("particle").getAsString());
    }

    @Test
    void anExplicitDiffuseLightingIsKept() {
        JsonObject m = json(ObjModels1165.convert("""
                {"loader": "forge:obj", "model": "m:models/item/gun.obj", "diffuseLighting": true}""".getBytes(StandardCharsets.UTF_8)));
        assertTrue(m.get("shade_quads").getAsBoolean());
        assertFalse(m.has("diffuseLighting"));
    }

    @Test
    void objModelsNestedInAnotherLoaderAreConverted() {
        JsonObject m = json(ObjModels1165.convert("""
                {"loader": "m:layered", "layers": {"solid": {"loader": "forge:obj", "model": "m:models/block/a.obj", "flip-v": true}}}"""
                .getBytes(StandardCharsets.UTF_8)));
        JsonObject inner = m.getAsJsonObject("layers").getAsJsonObject("solid");
        assertTrue(inner.get("flip_v").getAsBoolean());
        assertEquals("m:layered", m.get("loader").getAsString());
    }

    @Test
    void otherModelsAreLeftAsTheyAre() {
        byte[] plain = """
                {"parent": "block/cube_all", "textures": {"all": "m:block/stone"}}""".getBytes(StandardCharsets.UTF_8);
        assertSame(plain, ObjModels1165.convert(plain));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> in = new LinkedHashMap<>();
        in.put("assets/m/models/block/stone.json", plain);
        in.put("assets/m/models/block/pipe.json", """
                {"loader": "forge:obj", "model": "m:models/block/pipe.obj"}""".getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = ObjModels1165.convertAll(in, stats);
        assertSame(plain, out.get("assets/m/models/block/stone.json"));
        assertEquals(1, stats.total());
    }
}
