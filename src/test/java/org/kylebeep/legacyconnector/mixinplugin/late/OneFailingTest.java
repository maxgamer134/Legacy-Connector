package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * One structure, one placement modifier and two features of a chunk, one of them in no registry, throw, and everything else of its decoration stands exactly where it stands when they
 * do nothing: the game's own decoration with its classes as the real Mixin makes them ({@link OneFailingRun}).
 */
class OneFailingTest {
    private static final String START = "net.minecraft.world.level.levelgen.structure.StructureStart",
            PLACED = "net.minecraft.world.level.levelgen.placement.PlacedFeature", CONFIGURED = "net.minecraft.world.level.levelgen.feature.ConfiguredFeature";
    private static final String HOSTED = "-Dlegacyconnector.forge1201.mods=oldmod";

    @TempDir
    static Path dir;
    private static List<String> quiet, failing, alone, before;

    @BeforeAll
    static void run() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir);
        before = FakePlayers1201MixinTest.run(dir, "before", root, HOSTED, OneFailingRun.class.getName(), "throws");
        Files.writeString(root.resolve("one.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\","
                + "\"injectors\":{\"defaultRequire\":1},\"mixins\":[\"StructureStartGuardMixin\",\"PlacedFeatureGuardMixin\",\"LegacyFeatureGuardMixin\"]}");
        FakePlayers1201MixinTest.run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(),
                dir.resolve("StructureStart.class").toString(), "one.json", START, PLACED, CONFIGURED, root.toString());
        for (String made : List.of(START, PLACED, CONFIGURED)) {
            Path to = root.resolve(made.replace('.', '/') + ".class");
            Files.createDirectories(to.getParent());
            Files.move(dir.resolve(made.substring(made.lastIndexOf('.') + 1) + ".class"), to);
        }
        quiet = FakePlayers1201MixinTest.run(dir, "quiet", root, HOSTED, OneFailingRun.class.getName(), "quiet");
        failing = FakePlayers1201MixinTest.run(dir, "failing", root, HOSTED, OneFailingRun.class.getName(), "throws");
        alone = FakePlayers1201MixinTest.run(dir, "alone", root, "-Dlegacyconnector.forge1201.mods=", OneFailingRun.class.getName(), "throws");
    }

    private static List<String> lines(List<String> out, String start) {
        return out.stream().filter(l -> l.startsWith(start)).toList();
    }

    @Test
    void everythingElseStandsWhereItStandsWithoutTheFailure() {
        assertFalse(String.join(" ", quiet).contains(" threw while "), String.join(" | ", quiet));
        // bricks, gold, diamond and emerald blocks, coal, iron and emerald ore, each time
        assertEquals(14, lines(quiet, "placed ").size(), String.join(" | ", quiet));
        assertEquals(lines(quiet, "placed ").stream().filter(l -> !l.startsWith("placed gold_block ")).toList(), lines(failing, "placed "), String.join(" | ", failing));
        assertEquals(List.of(), lines(failing, "escaped "));
    }

    @Test
    void eachFailingOneIsNamedOnceWithTheChunk() {
        for (String name : List.of("structure newmod:broken_house", "feature newmod:b_modifier", "feature newmod:d_feature", "feature " + OneFailingRun.class.getName() + "$Ore")) {
            assertEquals(1, failing.stream().filter(l -> l.contains(name + " threw while chunk [0, 0] generated")).count(), name + " in " + String.join(" | ", failing));
        }
        assertFalse(String.join(" ", failing).contains("newmod:house "));
    }

    @Test
    void withNoOldModTheFailureGoesOnAsInTheGame() {
        assertEquals(List.of("escaped net.minecraft.ReportedException: Feature placement", "escaped net.minecraft.ReportedException: Feature placement"), lines(alone, "escaped "));
    }

    /** What was lost: with the first structure's failure all that comes after it. */
    @Test
    void withoutTheMixinsTheRestOfTheChunkIsMissing() {
        assertEquals(2, lines(before, "escaped ").size());
        assertTrue(lines(before, "placed ").stream().allMatch(l -> l.startsWith("placed bricks ")), String.join(" | ", before));
    }

    @Test
    void theyAreInTheListOfMixins() throws Exception {
        try (var in = OneFailingTest.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            String list = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(list.contains("\"StructureStartGuardMixin\"") && list.contains("\"PlacedFeatureGuardMixin\""));
        }
    }
}
