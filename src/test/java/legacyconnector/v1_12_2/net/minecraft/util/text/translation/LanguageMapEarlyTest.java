package legacyconnector.v1_12_2.net.minecraft.util.text.translation;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

class LanguageMapEarlyTest {
    private static void withEarlyTable(Map<String, String> translations, Runnable check) throws Exception {
        var early = Class.forName(LanguageMap.class.getName() + "$Early");
        var table = early.getDeclaredField("table");
        var count = early.getDeclaredField("mods");
        table.setAccessible(true);
        count.setAccessible(true);
        Object previous = table.get(null);
        int previousCount = count.getInt(null);
        try {
            table.set(null, translations);
            count.setInt(null, org.kylebeep.legacyconnector.core.LegacyMods.all().size());
            check.run();
        } finally {
            table.set(null, previous);
            count.setInt(null, previousCount);
        }
    }

    /** IC2's Localization takes "the one Map field" of LanguageMap and the method returning a LanguageMap. */
    @Test void languageTableIsTheOnlyMapFieldReflection() throws Exception {
        var maps = new java.util.ArrayList<String>();
        for (var f : LanguageMap.class.getDeclaredFields()) if (Map.class.isAssignableFrom(f.getType())) maps.add(f.getName());
        assertEquals(java.util.List.of("languageList"), maps);
    }

    @Test void earlyLookupAndExistenceCheckAgree() throws Exception {
        withEarlyTable(Map.of("example.early", "Early value", "example.blank", ""), () -> {
            var lang = new LanguageMap();
            assertEquals("Early value", lang.translateKey("example.early"));
            assertTrue(lang.isKeyTranslated("example.early"));
            assertTrue(I18n.canTranslate("example.early"));
            assertEquals("Early value", I18n.translateToLocal("example.early"));
            assertEquals("", lang.translateKey("example.blank"));
            assertTrue(lang.isKeyTranslated("example.blank"));
            assertEquals("example.missing", lang.translateKey("example.missing"));
            assertFalse(lang.isKeyTranslated("example.missing"));
            assertFalse(I18n.canTranslate("example.missing"));
            lang.languageList.put("example.early", "Injected value");
            assertEquals("Injected value", lang.translateKey("example.early"));
            assertTrue(lang.isKeyTranslated("example.early"));
        });
    }

    /** A mod finds the table by its type and renames what has another name for the season, entry by entry (BuildCraft's ChristmasHandler). */
    @Test void aModRenamesTextsByWalkingThroughTheTable() throws Exception {
        withEarlyTable(Map.of("fluid.example_oil", "Oil", "example.winter.fluid.example_oil", "Raw Chocolate", "fluid.example_water", "Water"), () -> {
            var lang = new LanguageMap();
            Map<String, String> found = null;
            try {
                for (var f : LanguageMap.class.getDeclaredFields()) {
                    if (f.getType() != Map.class) continue;
                    f.setAccessible(true);
                    @SuppressWarnings("unchecked") var table = (Map<String, String>) f.get(lang);
                    found = table;
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            final Map<String, String> table = found;
            int walked = 0;
            for (var entry : table.entrySet()) {
                walked++;
                String winter = table.get("example.winter." + entry.getKey());
                if (winter != null) assertEquals("Oil", entry.setValue(winter));
            }
            assertEquals(table.size(), walked);
            assertEquals("Raw Chocolate", lang.translateKey("fluid.example_oil"));
            assertEquals("Water", lang.translateKey("fluid.example_water"));
            assertEquals("Raw Chocolate", table.get("fluid.example_oil"));
            assertEquals("Oil", new LanguageMap().translateKey("fluid.example_oil"), "another table keeps its texts");
        });
    }

    /** The table holds 1.12's own texts and the game's, not only the mods'; a key nobody has is not in it. */
    @Test void theTableHoldsTheGamesTexts() throws Exception {
        withEarlyTable(Map.of(), () -> {
            var table = new LanguageMap().languageList;
            assertEquals(I18n.translateToLocal("item.apple.name"), table.get("item.apple.name"));
            assertTrue(table.keySet().contains("item.apple.name"));
            assertFalse(table.containsKey("example.nobody"));
            assertNull(table.get("example.nobody"));
            table.put("example.nobody", "Somebody");
            assertTrue(table.entrySet().contains(Map.entry("example.nobody", "Somebody")));
            assertEquals("Somebody", table.remove("example.nobody"));
            assertFalse(table.containsKey("example.nobody"));
        });
    }

    /** Forge asked the old table for a fluid's name, so a text a mod changed there is the name. */
    @Test void aFluidHasTheNameFromTheTable() throws Exception {
        withEarlyTable(Map.of("fluid.example_oil", "Oil"), () -> {
            var fluid = new legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid("example_oil", null, null);
            I18n.localizedName.languageList.put("fluid.example_oil", "Raw Chocolate");
            try {
                assertEquals("Raw Chocolate", fluid.getLocalizedName(null));
            } finally {
                I18n.localizedName.languageList.remove("fluid.example_oil");
            }
            assertEquals("Oil", fluid.getLocalizedName(null));
        });
    }

    /** A name a 1.7.10 mod gave in code, and the order the mods' files are read in: a key two versions of a mod share says what the 1.12 one says. */
    @Test void namesOfOtherVersionsCount() throws Exception {
        org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.put("en_US", "tile.lctest.early.ore.name", "Early Ore");
        withEarlyTable(Map.of(), () -> {
            assertTrue(I18n.canTranslate("tile.lctest.early.ore.name"));
            assertEquals("Early Ore", I18n.translateToLocal("tile.lctest.early.ore.name"));
        });
        var older = new org.kylebeep.legacyconnector.core.LegacyModRecord("1.7.10", "older", "older.Mod", null, null, com.google.gson.JsonParser.parseString("{modernId:older}").getAsJsonObject());
        var own = new org.kylebeep.legacyconnector.core.LegacyModRecord("1.12.2", "own", "own.Mod", null, null, com.google.gson.JsonParser.parseString("{modernId:own}").getAsJsonObject());
        assertEquals(java.util.List.of(own, older), LanguageMap.ownVersionFirst(java.util.List.of(older, own)));
    }

    @Test void realEnderIoLanguageEntryIsRecognizedWhenProvided() throws Exception {
        String jarPath = System.getenv("DJ2_ENDERIO_JAR");
        org.junit.jupiter.api.Assumptions.assumeTrue(jarPath != null && !jarPath.isBlank());
        try (var jar = new ZipFile(Path.of(jarPath).toFile());
             var in = jar.getInputStream(jar.getEntry("assets/enderio/lang/en_us.lang"))) {
            Map<String, String> table = LanguageMap.parseLangFile(in);
            String key = "item.item_location_printout.chat.addTarget";
            assertEquals("Added target", table.get(key));
            withEarlyTable(table, () -> {
                var lang = new LanguageMap();
                assertEquals("Added target", lang.translateKey(key));
                assertTrue(lang.isKeyTranslated(key));
            });
        }
    }
}
