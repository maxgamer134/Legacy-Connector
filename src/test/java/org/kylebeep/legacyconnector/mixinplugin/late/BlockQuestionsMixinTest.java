package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * What a block of an old mod is asked by bone meal, by an explosion and by a tool, with the game's classes as the real Mixin makes them, and the same without
 * the layer's mixins ({@link BlockQuestionsRun}).
 */
class BlockQuestionsMixinTest {
    private static final List<String> OLD = List.of("1.14.4", "1.16.5", "1.18.2"), LATER = List.of("1.19.2", "1.20.1");

    @TempDir
    static Path dir;
    private static List<String> with, without;

    @BeforeAll
    static void run() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir);
        without = FakePlayers1201MixinTest.run(dir, "without", root, "-Dfile.encoding=UTF-8", BlockQuestionsRun.class.getName(), dir.resolve("mods-without").toString());
        String start = "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\",\"injectors\":{\"defaultRequire\":1}";
        // the guarded one as the plugin itself hands it out
        Files.writeString(root.resolve("guarded.json"), start + ",\"plugin\":\"org.kylebeep.legacyconnector.mixinplugin.LegacyMixinPlugin\",\"mixins\":[]}");
        Files.writeString(root.resolve("plain.json"), start + ",\"mixins\":[\"ExplosionHarvestMixin\",\"ItemStackStateSpeed1165Mixin\"]}");
        String[][] targets = {{"guarded.json", "net.neoforged.neoforge.event.entity.player.BonemealEvent"},
                {"plain.json", "net.minecraft.world.level.block.state.BlockBehaviour"}, {"plain.json", "net.minecraft.world.item.ItemStack"}};
        // into the class path only when all are made: a changed class must not be read by the next application
        for (String[] t : targets) {
            FakePlayers1201MixinTest.run(dir, "apply-" + t[1], root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(),
                    dir.resolve(t[1]).toString(), t[0], t[1], root.toString());
        }
        for (String[] t : targets) {
            Path made = root.resolve(t[1].replace('.', '/') + ".class");
            Files.createDirectories(made.getParent());
            Files.move(dir.resolve(t[1]), made);
        }
        with = FakePlayers1201MixinTest.run(dir, "with", root, "-Dfile.encoding=UTF-8", BlockQuestionsRun.class.getName(), dir.resolve("mods-with").toString());
    }

    private static void has(List<String> out, String line) {
        assertTrue(out.contains(line), () -> line + " expected in " + String.join(" | ", out));
    }

    @Test
    void boneMealAsksAnOldModsBlockOnceAndNotWhenAListenerDecided() {
        for (List<String> versions : List.of(OLD, LATER)) for (String v : versions) {
            has(with, v + " meal  true [valid, success, grow]");
            has(with, v + " meal refuses false []");
            has(with, v + " meal reads true [valid, valid, success, grow]");
            has(without, v + " meal  true [valid, valid, success, grow]");
            has(without, v + " meal refuses false [valid]");
        }
        has(with, "native meal  true [valid, valid, success, grow]");
        has(with, "native meal refuses false [valid]");
        assertEquals(6, with.stream().filter("  read true"::equals).count(), "a listener reads the block's answer");
    }

    @Test
    void anExplosionTellsNoBlockOfABreakBefore119() {
        for (String v : OLD) {
            has(with, v + " explosion [drops?, drops, exploded]");
            has(without, v + " explosion [drops?, broken, drops, exploded]");
        }
        for (String v : LATER) has(with, v + " explosion [drops?, broken, drops, exploded]");
        has(with, "native explosion [drops?, broken, drops, exploded]");
    }

    /** Lit: a shovel's block; else a pickaxe's. The tags, unbound here, tell neither. */
    @Test
    void aToolDigsAsFastAsTheStateSays() {
        has(with, "1.16.5 speed 4.0 1.0 1.0 4.0 1.0");
        has(without, "1.16.5 speed 1.0 1.0 1.0 1.0 1.0");
    }

    @Test
    void thePlainOnesAreInTheListOfMixins() throws Exception {
        try (var in = BlockQuestionsMixinTest.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(json.contains("\"ExplosionHarvestMixin\"") && json.contains("\"ItemStackStateSpeed1165Mixin\""));
        }
    }
}
