package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182;

/** Forge 1.18.2's Tag.Builder as the loader's entry list (ATM7 run 73: KubeJS cast TagLoader.load's map values to its builder). */
class TagBuilder1182Test {
    @BeforeAll
    static void boot() throws Exception {
        Worldgen1192Test.bootstrap();
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void theLoadersListsAreTheLegacyBuildersAndWriteThrough() {
        // what TagLoader.load does with the factory the mixin hands it
        Function factory = TagBuilder1182.listFactory(k -> new java.util.ArrayList<>());
        Map<Identifier, List<TagLoader.EntryWithSource>> map = new HashMap<>();
        Identifier id = Identifier.parse("minecraft:logs");
        List<TagLoader.EntryWithSource> list = (List<TagLoader.EntryWithSource>) map.computeIfAbsent(id, factory);
        list.add(new TagLoader.EntryWithSource(TagEntry.element(Identifier.parse("minecraft:oak_log")), "vanilla"));

        // a 1.18.2 mod: (Tag.Builder) value, its entries field, addElement, a new builder put into the map
        TagBuilder1182 builder = (TagBuilder1182) map.get(id);
        assertSame(builder, builder.entries);
        builder.addElement(Identifier.parse("kubejs:log"), "kubejs");
        builder.removeElement(Identifier.parse("minecraft:oak_log"), "kubejs");
        map.put(Identifier.parse("kubejs:new"), TagBuilder1182.tag().addTag(id, "kubejs"));

        assertEquals(3, list.size());
        assertEquals(2, builder.getEntries().count());
        assertEquals(1, builder.getRemoveEntries().count());
        assertTrue(list.get(2).remove());
        assertEquals("kubejs", map.get(Identifier.parse("kubejs:new")).get(0).source());
    }

    @Test
    void tagFilesRoundTrip() {
        JsonObject json = JsonParser.parseString("{\"replace\":true,\"values\":[\"minecraft:stone\",{\"id\":\"#minecraft:logs\",\"required\":false}],"
                + "\"remove\":[\"minecraft:dirt\"]}").getAsJsonObject();
        TagBuilder1182 b = TagBuilder1182.tag().addElement(Identifier.parse("minecraft:gone"), "old").addFromJson(json, "pack");
        assertEquals(3, b.size(), "replace clears the earlier entry");
        JsonObject out = b.serializeToJson();
        assertTrue(out.get("replace").getAsBoolean());
        assertEquals(2, out.getAsJsonArray("values").size());
        assertEquals(1, out.getAsJsonArray("remove").size());
    }
}
