package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** A mod block that draws one of vanilla's own models keeps the render layer of the mod block (the modern game picks the layer by block or by model). */
class VanillaModelLayer1122Test {
    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    @Test void aVanillaModelIsWrappedWithTheBlocksLayer() {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        var id = Identifier.fromNamespaceAndPath("somemod", "lit_glass");
        JsonObject variant = Assets1122.withRenderType(json("{\"model\":\"minecraft:block/glass\",\"y\":90}"), "minecraft:cutout", id, out).getAsJsonObject();
        assertEquals("somemod:block/lc1122/rt/minecraft_block_glass_cutout", variant.get("model").getAsString());
        assertEquals(90, variant.get("y").getAsInt());
        var file = out.get("assets/somemod/models/block/lc1122/rt/minecraft_block_glass_cutout.json");
        assertTrue(file != null, "wrapper model written: " + out.keySet());
        JsonObject wrapper = json(new String(file.get(), StandardCharsets.UTF_8));
        assertEquals("minecraft:block/glass", wrapper.get("parent").getAsString());
        assertEquals("minecraft:cutout", wrapper.get("render_type").getAsString());
    }

    @Test void aSolidBlockKeepsTheVanillaModelItself() {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        var id = Identifier.fromNamespaceAndPath("somemod", "plain");
        JsonObject variant = Assets1122.withRenderType(json("{\"model\":\"minecraft:block/stone\"}"), null, id, out).getAsJsonObject();
        assertEquals("minecraft:block/stone", variant.get("model").getAsString());
        assertTrue(out.isEmpty());
    }

    /** A composite draws each child in the child's own layers: the block's layer goes to the children, one with a layer of its own keeps it. */
    @Test void aCompositesChildrenGetTheBlocksLayer() {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        var id = Identifier.fromNamespaceAndPath("somemod", "leaves");
        put(out, "block/layered", "{\"parent\":\"minecraft:block/stone\",\"render_type\":\"minecraft:translucent\"}");
        put(out, "block/fruit", "{\"parent\":\"minecraft:block/stone\"}");
        put(out, "block/both", """
                {"loader": "neoforge:composite", "children": {
                 "part0": {"loader": "legacyconnector:variant1122", "model": "minecraft:block/oak_leaves"},
                 "part1": {"parent": "somemod:block/fruit", "transform": {"translation": [0, 0.5, 0]}},
                 "part2": {"loader": "legacyconnector:variant1122", "model": "somemod:block/fruit", "render_type": "minecraft:cutout"},
                 "part3": {"loader": "legacyconnector:variant1122", "model": "somemod:block/layered"}}}""");
        JsonObject variant = Assets1122.withRenderType(json("{\"model\":\"somemod:block/both\"}"), "minecraft:cutout_mipped", id, out).getAsJsonObject();
        assertEquals("somemod:block/both_cutout_mipped", variant.get("model").getAsString());
        JsonObject children = json(new String(out.get("assets/somemod/models/block/both_cutout_mipped.json").get(), StandardCharsets.UTF_8)).getAsJsonObject("children");
        assertEquals("minecraft:cutout_mipped", children.getAsJsonObject("part0").get("render_type").getAsString());
        assertEquals("minecraft:cutout_mipped", children.getAsJsonObject("part1").get("render_type").getAsString());
        assertEquals("minecraft:cutout", children.getAsJsonObject("part2").get("render_type").getAsString());
        assertEquals("somemod:block/layered", children.getAsJsonObject("part3").get("model").getAsString());
        assertTrue(!children.getAsJsonObject("part3").has("render_type"), "the model's own translucent layer stays");
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, String content) {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        out.put("assets/somemod/models/" + path + ".json", () -> bytes);
    }
}
