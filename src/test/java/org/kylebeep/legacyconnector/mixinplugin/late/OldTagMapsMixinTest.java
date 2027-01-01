package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Hooks of 1.18.2 mods in the building of tags, with the real Mixin, over the game's loader and the layer's builder ({@link OldTagMapsRun}). */
class OldTagMapsMixinTest {
    private static final String LOADER = "net.minecraft.tags.TagLoader", BUILDER = "org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182";

    @TempDir
    Path dir;

    private List<String> tags(String layer, String mod) throws Exception {
        return tags(layer, mod, OldTagMapsRun.class);
    }

    private List<String> tags(String layer, String mod, Class<?> main) throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir);
        String end = "],\"injectors\":{\"defaultRequire\":1}}", start = "\"required\":true,\"compatibilityLevel\":\"JAVA_21\",\"mixins\":[";
        Files.writeString(root.resolve("layer.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\"," + start + layer + end);
        Files.writeString(root.resolve("mod.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixinplugin.late.tags\"," + start + mod + end);
        FakePlayers1201MixinTest.run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(),
                dir.resolve("TagLoader.class").toString(), "layer.json,mod.json", LOADER, BUILDER);
        for (String name : List.of(LOADER, BUILDER)) {
            Path target = root.resolve(name.replace('.', '/') + ".class");
            Files.createDirectories(target.getParent());
            Files.move(dir.resolve(name.substring(name.lastIndexOf('.') + 1) + ".class"), target);
        }
        return FakePlayers1201MixinTest.run(dir, "ask", root, "-Dfile.encoding=UTF-8", main.getName()).stream()
                .filter(l -> l.startsWith("TAG ")).map(l -> l.substring(4)).toList();
    }

    private static final String LAYER = "\"TagLoaderLegacyBuilderMixin\"";

    @Test
    void theFinishedTagsAreTheOnesTheModKnowsAndItsOwnReachTheGame() throws Exception {
        List<String> out = tags(LAYER, "\"MapHook\"");
        assertTrue(out.containsAll(List.of("seen plain [b, a]", "seen above [c, b, a]", "seen replaced [a]", "seen less [b]")), out.toString());
        assertEquals(List.of("game plain [b, a]", "game above [c, b, a]", "game replaced [mine]", "game holed none", "game less [b]"), game(out));
    }

    /** The control: the game's own map has plain collections. */
    @Test
    void withoutTheLayerTheModFails() throws Exception {
        List<String> out = tags("", "\"MapHook\"");
        assertEquals(1, out.size(), out.toString());
        assertTrue(out.get(0).matches("threw class java\\.util\\.ImmutableCollections\\$List\\w+ cannot be cast to class .*Tag1171"), out.toString());
    }

    @Test
    void aHookInTheBuilderChangesWhatTheGameBuilds() throws Exception {
        List<String> out = tags(LAYER, "\"BuilderHook\"");
        assertEquals(List.of("game plain [b, a]", "game above [c, b, a]", "game replaced [a]", "game holed [a]", "game less [b]"), game(out));
        assertEquals(5, out.stream().filter(l -> l.startsWith("missing ")).count(), out.toString());
    }

    @Test
    void withoutAnyHookTheTagsAreTheGames() throws Exception {
        assertEquals(List.of("game plain [b, a]", "game above [c, b, a]", "game replaced [a]", "game holed none", "game less [b]"), tags(LAYER, ""));
    }

    /** A recipe viewer's reader, step for step, on the game's own tag files: which elements and tags each file names, by the kind of its entries. */
    @Test
    void aReaderOfTheEntriesFindsWhatTheTagFilesName() throws Exception {
        List<String> out = tags(LAYER, "\"EntryKindsHook\"", OldTagFilesRun.class);
        for (String tag : List.of("planks", "logs", "logs_that_burn", "own")) {
            String file = out.stream().filter(l -> l.startsWith("file " + tag + " ")).findFirst().orElse("no file " + tag);
            assertTrue(out.contains(file.replaceFirst("file", "read")), file + " in " + out);
        }
        assertTrue(out.stream().anyMatch(l -> l.startsWith("read planks [minecraft:oak_planks, ") && l.endsWith("] []")), out.toString());
        assertTrue(out.stream().anyMatch(l -> l.startsWith("read logs [") && l.contains("minecraft:logs_that_burn")), out.toString());
        assertTrue(out.contains("read own [minecraft:stone, minecraft:dirt] [minecraft:planks, minecraft:logs]"), out.toString());
    }

    private static List<String> game(List<String> out) {
        return out.stream().filter(l -> l.startsWith("game ")).toList();
    }
}
