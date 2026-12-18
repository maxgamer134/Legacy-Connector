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

    // ---- which layout, by the Patchouli that will read the book (DataConverter1201.patchouliReader) ----

    private static final String BOOK = "data/mymod/patchouli_books/manual/book.json";
    private static final String DATA_ENTRY = "data/mymod/patchouli_books/manual/en_us/entries/start.json";
    private static final String ASSET_ENTRY = "assets/mymod/patchouli_books/manual/en_us/entries/start.json";

    /** A book in the pre-1.20 layout (contents in data/), as 1.16 to 1.19.2 jars ship it. */
    private static Map<String, byte[]> dataBook() {
        Map<String, byte[]> jar = new LinkedHashMap<>();
        jar.put(BOOK, b("{\"name\":\"Manual\"}"));
        jar.put(DATA_ENTRY, b("{\"category\":\"mymod:basics\",\"pages\":[]}"));
        return jar;
    }

    /** A book in the 1.20 layout (use_resource_pack, contents in assets/), as 1.20.1 jars ship it. */
    private static Map<String, byte[]> assetsBook() {
        Map<String, byte[]> jar = new LinkedHashMap<>();
        jar.put(BOOK, b("{\"name\":\"Manual\",\"use_resource_pack\":true}"));
        jar.put(ASSET_ENTRY, b("{\"category\":\"mymod:basics\",\"pages\":[]}"));
        return jar;
    }

    /** Converts with the native Patchouli installed or not and a hosted Patchouli of {@code hosted} ("-": none). */
    private static Map<String, byte[]> convert(Map<String, byte[]> jar, boolean nativeInstalled, String hosted) {
        var beforeNative = DataConverter1201.nativeBuild;
        var beforeHosted = DataConverter1201.hostedVersion;
        DataConverter1201.nativeBuild = id -> nativeInstalled && id.equals("patchouli");
        DataConverter1201.hostedVersion = id -> id.equals("patchouli") ? hosted : "-";
        try {
            return DataConverter1201.convertAll(jar, new DataConverter1201.Stats());
        } finally {
            DataConverter1201.nativeBuild = beforeNative;
            DataConverter1201.hostedVersion = beforeHosted;
        }
    }

    private static void assertAssetsLayout(Map<String, byte[]> out) {
        assertTrue(json(out, BOOK).get("use_resource_pack").getAsBoolean());
        assertTrue(out.containsKey(ASSET_ENTRY));
        assertFalse(out.containsKey(DATA_ENTRY));
    }

    private static void assertDataLayout(Map<String, byte[]> out) {
        assertFalse(json(out, BOOK).has("use_resource_pack"));
        assertTrue(out.containsKey(DATA_ENTRY));
    }

    @Test
    void theNativePatchouliGetsTheAssetsLayout() {
        // native wins over a hosted build of any era (it is the one that loads)
        assertAssetsLayout(convert(dataBook(), true, "-"));
        assertAssetsLayout(convert(dataBook(), true, "1.16.5"));
    }

    @Test
    void aHostedPatchouliOfTheBooksOwnEraReadsItAsItIs() {
        // a 1.16 book read by the hosted 1.16 Patchouli (data/ in the jar)
        Map<String, byte[]> out = convert(dataBook(), false, "1.16.5");
        assertDataLayout(out);
        assertFalse(out.containsKey(ASSET_ENTRY));
        // a 1.20.1 book read by the hosted 1.20.1 Patchouli (assets/)
        assertAssetsLayout(convert(assetsBook(), false, "1.20.1"));
    }

    @Test
    void aNewerHostedPatchouliGetsTheLayoutItReads() {
        // a 1.18.2 jar's data/ book read by a hosted 1.20.1 Patchouli: moved to assets/ (1.20 reads nothing else)
        assertAssetsLayout(convert(dataBook(), false, "1.20.1"));
        // a 1.16 jar's data/ book read by a hosted 1.18.2 Patchouli: 1.17 to 1.19.2 still read data/ in the jar, the book is left as it is
        Map<String, byte[]> out = convert(dataBook(), false, "1.18.2");
        assertDataLayout(out);
        assertFalse(out.containsKey(ASSET_ENTRY));
    }

    @Test
    void anOlderHostedPatchouliGetsTheContentsBackInData() {
        // a 1.20.1 jar's assets/ book read by a hosted 1.16 Patchouli (data/ only): the contents are copied to data/ and the flag goes
        Map<String, byte[]> out = convert(assetsBook(), false, "1.16.5");
        assertDataLayout(out);
        assertTrue(out.containsKey(ASSET_ENTRY), "the assets copy stays");
        // read by a hosted 1.18.2 Patchouli: it reads assets/ with the flag, nothing changes
        Map<String, byte[]> both = assetsBook();
        Map<String, byte[]> kept = convert(both, false, "1.18.2");
        assertTrue(json(kept, BOOK).get("use_resource_pack").getAsBoolean());
        assertFalse(kept.containsKey(DATA_ENTRY));
    }

    @Test
    void withoutAnyPatchouliTheBookIsLeftAlone() {
        Map<String, byte[]> out = convert(dataBook(), false, "-");
        assertDataLayout(out);
        assertFalse(out.containsKey(ASSET_ENTRY));
    }
}
