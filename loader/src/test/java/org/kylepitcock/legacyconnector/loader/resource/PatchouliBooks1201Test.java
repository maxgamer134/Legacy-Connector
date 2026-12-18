package org.kylepitcock.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The jar's resources as an in-memory entry map, the way {@code Forge1201Transformer} hands them to {@link DataConverter1201#convertAll}. */
class PatchouliBooks1201Test {
    private static byte[] b(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static JsonObject json(Map<String, byte[]> out, String path) {
        return JsonParser.parseString(new String(out.get(path), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void dataContentsMoveToAssetsAndTheFlagIsSet() {
        Map<String, byte[]> jar = new LinkedHashMap<>();
        jar.put("data/mymod/patchouli_books/manual/book.json", b("{\"name\":\"Manual\",\"use_resource_pack\":false}"));
        jar.put("data/mymod/patchouli_books/manual/en_us/categories/basics.json", b("{\"name\":\"Basics\"}"));
        jar.put("data/mymod/patchouli_books/manual/en_us/entries/basics/start.json", b("{\"category\":\"mymod:basics\",\"pages\":[]}"));
        jar.put("data/mymod/patchouli_books/manual/en_us/templates/t.json", b("{\"components\":[]}"));
        jar.put("data/mymod/patchouli_books/manual/en_us/entries/basics/dup.json", b("{\"from\":\"data\"}"));
        jar.put("assets/mymod/patchouli_books/manual/en_us/entries/basics/dup.json", b("{\"from\":\"assets\"}"));
        jar.put("data/mymod/recipes/r.json", b("{}"));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = PatchouliBooks1201.apply(jar, stats);

        assertTrue(json(out, "data/mymod/patchouli_books/manual/book.json").get("use_resource_pack").getAsBoolean());
        assertEquals("Manual", json(out, "data/mymod/patchouli_books/manual/book.json").get("name").getAsString());
        assertTrue(out.containsKey("assets/mymod/patchouli_books/manual/en_us/categories/basics.json"));
        assertTrue(out.containsKey("assets/mymod/patchouli_books/manual/en_us/entries/basics/start.json"));
        assertTrue(out.containsKey("assets/mymod/patchouli_books/manual/en_us/templates/t.json"));
        assertEquals("assets", json(out, "assets/mymod/patchouli_books/manual/en_us/entries/basics/dup.json").get("from").getAsString());
        assertFalse(out.keySet().stream().anyMatch(p -> p.startsWith("data/mymod/patchouli_books/manual/") && !p.endsWith("/book.json")));
        assertTrue(out.containsKey("data/mymod/recipes/r.json"));
        assertEquals(1, stats.counts.get("patchouli_use_resource_pack"));
        assertEquals(1, stats.counts.get("patchouli_contents_to_assets"));
    }

    @Test
    void absentFlagCountsAsFalse() {
        Map<String, byte[]> jar = new LinkedHashMap<>();
        jar.put("data/mymod/patchouli_books/manual/book.json", b("﻿{\"name\":\"Manual\"}"));
        Map<String, byte[]> out = PatchouliBooks1201.apply(jar, new DataConverter1201.Stats());
        assertTrue(json(out, "data/mymod/patchouli_books/manual/book.json").get("use_resource_pack").getAsBoolean());
    }

    @Test
    void aBookInTheNewLayoutAndAJarWithoutBooksAreKept() {
        Map<String, byte[]> jar = new LinkedHashMap<>();
        byte[] book = b("{\"name\":\"Manual\",\"use_resource_pack\":true}");
        jar.put("data/mymod/patchouli_books/manual/book.json", book);
        jar.put("assets/mymod/patchouli_books/manual/en_us/entries/a.json", b("{}"));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = PatchouliBooks1201.apply(jar, stats);
        assertSame(book, out.get("data/mymod/patchouli_books/manual/book.json"));
        assertEquals(jar.keySet(), out.keySet());
        assertEquals(0, stats.total());

        Map<String, byte[]> none = new LinkedHashMap<>();
        none.put("data/mymod/recipes/r.json", b("{}"));
        assertSame(none, PatchouliBooks1201.apply(none, stats));
    }

    @Test
    void anExtensionBookBecomesResourcesOfTheTargetBook() {
        Map<String, byte[]> jar = new LinkedHashMap<>();
        jar.put("data/addon/patchouli_books/lexicon/book.json", b("{\"name\":\"x\",\"extend\":\"base:lexicon\",\"use_resource_pack\":true}"));
        jar.put("assets/addon/patchouli_books/lexicon/en_us/categories/realm.json", b("{\"name\":\"Realm\",\"parent\":\"base:misc\",\"icon\":\"addon:realm\"}"));
        jar.put("assets/addon/patchouli_books/lexicon/en_us/entries/realm/mead.json", b("{\"category\":\"addon:realm\",\"icon\":\"addon:mead\",\"pages\":["
                + "{\"type\":\"patchouli:text\",\"text\":\"See $(l:addon:realm/other#a)this$(/l) and $(l:base:intro)that$(/l).\"},"
                + "{\"type\":\"addon:frame\",\"recipe\":\"addon:mead\"},"
                + "{\"type\":\"patchouli:relations\",\"entries\":[\"addon:realm/other\",\"base:intro\"]}]}"));
        jar.put("data/addon/patchouli_books/lexicon/en_us/entries/realm/other.json", b("{\"category\":\"realm\"}"));
        jar.put("assets/addon/patchouli_books/lexicon/en_us/templates/frame.json", b("{\"components\":[]}"));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = PatchouliBooks1201.apply(jar, stats);

        assertFalse(out.containsKey("data/addon/patchouli_books/lexicon/book.json"));
        assertFalse(out.keySet().stream().anyMatch(p -> p.contains("/addon/patchouli_books/")));
        String root = "assets/base/patchouli_books/lexicon/en_us/";
        JsonObject category = json(out, root + "categories/addon/realm.json");
        assertEquals("base:misc", category.get("parent").getAsString());      // the target book's own category is untouched
        assertEquals("addon:realm", category.get("icon").getAsString());      // an item id, not a reference
        JsonObject mead = json(out, root + "entries/addon/realm/mead.json");
        assertEquals("base:addon/realm", mead.get("category").getAsString());
        assertEquals("addon:mead", mead.get("icon").getAsString());
        var pages = mead.getAsJsonArray("pages");
        assertEquals("See $(l:base:addon/realm/other#a)this$(/l) and $(l:base:intro)that$(/l).", pages.get(0).getAsJsonObject().get("text").getAsString());
        assertEquals("base:addon/frame", pages.get(1).getAsJsonObject().get("type").getAsString());
        assertEquals("addon:mead", pages.get(1).getAsJsonObject().get("recipe").getAsString());
        assertEquals("base:addon/realm/other", pages.get(2).getAsJsonObject().getAsJsonArray("entries").get(0).getAsString());
        assertEquals("base:intro", pages.get(2).getAsJsonObject().getAsJsonArray("entries").get(1).getAsString());
        assertEquals("base:addon/realm", json(out, root + "entries/addon/realm/other.json").get("category").getAsString());
        assertTrue(out.containsKey(root + "templates/addon/frame.json"));
        assertEquals(1, stats.counts.get("patchouli_extension_merged"));
    }

    @Test
    void anExtensionWithoutAReadableTargetOnlyLosesItsBookJson() {
        Map<String, byte[]> jar = new LinkedHashMap<>();
        jar.put("data/addon/patchouli_books/lexicon/book.json", b("{\"extend\":\"Not A Book!\"}"));
        jar.put("assets/addon/patchouli_books/lexicon/en_us/entries/a.json", b("{}"));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = PatchouliBooks1201.apply(jar, stats);
        assertFalse(out.containsKey("data/addon/patchouli_books/lexicon/book.json"));
        assertTrue(out.containsKey("assets/addon/patchouli_books/lexicon/en_us/entries/a.json"));
        assertEquals(1, stats.counts.get("patchouli_extension_dropped"));
    }

    @Test
    void theWholeDataConversionRunsItForTheNativePatchouli() {
        var before = DataConverter1201.nativeBuild;
        DataConverter1201.nativeBuild = "patchouli"::equals;
        try {
            Map<String, byte[]> jar = new LinkedHashMap<>();
            jar.put("data/mymod/patchouli_books/manual/book.json", b("{\"name\":\"Manual\"}"));
            jar.put("data/mymod/patchouli_books/manual/en_us/entries/start.json", b("{\"category\":\"mymod:basics\",\"pages\":[]}"));
            Map<String, byte[]> out = DataConverter1201.convertAll(jar, new DataConverter1201.Stats());
            assertTrue(json(out, "data/mymod/patchouli_books/manual/book.json").get("use_resource_pack").getAsBoolean());
            assertTrue(out.containsKey("assets/mymod/patchouli_books/manual/en_us/entries/start.json"));
            assertFalse(out.containsKey("data/mymod/patchouli_books/manual/en_us/entries/start.json"));
        } finally {
            DataConverter1201.nativeBuild = before;
        }
    }

    @Test
    void aHostedLegacyPatchouliKeepsTheBookWhereItReadsIt() {
        var before = DataConverter1201.nativeBuild;
        DataConverter1201.nativeBuild = id -> false;
        try {
            Map<String, byte[]> jar = new LinkedHashMap<>();
            jar.put("data/mymod/patchouli_books/manual/book.json", b("{\"name\":\"Manual\"}"));
            jar.put("data/mymod/patchouli_books/manual/en_us/entries/start.json", b("{\"category\":\"mymod:basics\",\"pages\":[]}"));
            Map<String, byte[]> out = DataConverter1201.convertAll(jar, new DataConverter1201.Stats());
            assertFalse(json(out, "data/mymod/patchouli_books/manual/book.json").has("use_resource_pack"));
            assertTrue(out.containsKey("data/mymod/patchouli_books/manual/en_us/entries/start.json"));
            assertFalse(out.containsKey("assets/mymod/patchouli_books/manual/en_us/entries/start.json"));
        } finally {
            DataConverter1201.nativeBuild = before;
        }
    }
}
