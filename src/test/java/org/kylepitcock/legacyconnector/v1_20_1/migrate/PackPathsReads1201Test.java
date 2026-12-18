package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.junit.jupiter.api.Test;

/** A 1.20.1 mod's own data reads ({@link PackPaths1201#getResource} and friends): the 1.21.1 folder first, the path as written after it. */
class PackPathsReads1201Test {
    private static final Resource TEMPLATE = new Resource(null, () -> new ByteArrayInputStream(new byte[0]));
    private static final Resource OLD = new Resource(null, () -> new ByteArrayInputStream(new byte[0]));

    private static ResourceProvider provider(Map<String, Resource> files) {
        return loc -> Optional.ofNullable(files.get(loc.toString()));
    }

    @Test
    void aLegacyFolderIsReadFromTheModernOne() throws Exception {
        ResourceProvider p = provider(Map.of("mod:structure/tower/realm.nbt", TEMPLATE, "mod:tags/item/gems.json", TEMPLATE));
        assertSame(TEMPLATE, PackPaths1201.getResource(p, ResourceLocation.parse("mod:structures/tower/realm.nbt")).orElseThrow());
        assertSame(TEMPLATE, PackPaths1201.getResourceOrThrow(p, ResourceLocation.parse("mod:tags/items/gems.json")));
        assertTrue(PackPaths1201.open(p, ResourceLocation.parse("mod:structures/tower/realm.nbt")) != null);
    }

    @Test
    void thePathAsWrittenStillAnswersWhenTheModernOneIsMissing() {
        ResourceProvider p = provider(Map.of("mod:structures/old.nbt", OLD, "mod:textures/block/a.png", OLD));
        assertSame(OLD, PackPaths1201.getResource(p, ResourceLocation.parse("mod:structures/old.nbt")).orElseThrow());
        assertSame(OLD, PackPaths1201.getResource(p, ResourceLocation.parse("mod:textures/block/a.png")).orElseThrow());
    }

    private static Resource json(String text) {
        return new Resource(null, () -> new ByteArrayInputStream(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    private static com.google.gson.JsonElement read(ResourceProvider p, String loc) throws Exception {
        try (var in = PackPaths1201.open(p, ResourceLocation.parse(loc))) {
            return com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    @Test
    void aRecipeReadUnderTheLegacyFolderHasTheShapeItsModWrote() throws Exception {
        ResourceProvider p = provider(Map.of(
                "mod:recipe/sign.json", json("""
                        {"type":"minecraft:crafting_shaped","pattern":["1"],"key":{"1":{"item":"minecraft:stick"}},
                         "result":{"id":"mod:sign","count":2,"components":{"minecraft:custom_data":"{A:1}"}},
                         "neoforge:conditions":[{"type":"neoforge:not","value":{"type":"neoforge:mod_loaded","modid":"x"}},{"type":"mod:flag","flag":"sign"}]}"""),
                "mod:recipe/kept.json", json("""
                        {"type":"mod:press","result":{"id":"mod:plate"},"neoforge:conditions":[{"type":"neoforge:mod_loaded","modid":"y"}],
                         "legacyconnector:original":{"type":"mod:press","result":"mod:plate","time":20}}"""),
                "mod:recipe/odd.json", json("not json {")));
        assertEquals(com.google.gson.JsonParser.parseString("""
                {"type":"minecraft:crafting_shaped","pattern":["1"],"key":{"1":{"item":"minecraft:stick"}},
                 "result":{"item":"mod:sign","count":2,"nbt":"{A:1}"},
                 "conditions":[{"type":"forge:not","value":{"type":"forge:mod_loaded","modid":"x"}},{"type":"mod:flag","flag":"sign"}]}"""),
                read(p, "mod:recipes/sign.json"));
        assertEquals(com.google.gson.JsonParser.parseString("""
                {"type":"mod:press","result":"mod:plate","time":20,"conditions":[{"type":"forge:mod_loaded","modid":"y"}]}"""),
                read(p, "mod:recipes/kept.json"));
        try (var in = PackPaths1201.open(p, ResourceLocation.parse("mod:recipes/odd.json"))) {
            assertEquals("not json {", new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
        // the 1.21.1 path is the file as converted (the game's own reads)
        assertTrue(read(p, "mod:recipe/sign.json").getAsJsonObject().getAsJsonObject("result").has("id"));
    }

    @Test
    void aMissingFileNamesTheLocationTheModAskedFor() {
        var e = assertThrows(FileNotFoundException.class, () -> PackPaths1201.getResourceOrThrow(provider(Map.of()), ResourceLocation.parse("mod:loot_tables/a.json")));
        assertTrue(e.getMessage().equals("mod:loot_tables/a.json"), e.getMessage());
    }
}
