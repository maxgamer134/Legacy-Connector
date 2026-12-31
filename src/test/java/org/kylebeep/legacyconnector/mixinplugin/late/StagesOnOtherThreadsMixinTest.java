package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A 1.20.1 mod's hook on {@code ChunkStatus.generate}, and those on the stages, run once for each chunk and stage when another mod hands the stage to another
 * thread, by the real Mixin on the game's class.
 */
class StagesOnOtherThreadsMixinTest {
    private static final String FIXTURES = "org.kylebeep.legacyconnector.mixinplugin.late.stages.mixins";

    @Test
    void aStageThatMovesIsAskedOnceAndOnTheThreadThatMakesIt(@TempDir Path dir) throws Exception {
        for (boolean stages : new boolean[] {false, true}) {
            var hits = run(dir.resolve("now" + stages), true, stages);
            assertEquals(9, hits.size(), hits.toString());
            // asked, asked at the stage's own lambda, made; the second look of the other mod is only there when a stage is run again
            hits.forEach((way, hit) -> assertEquals("1 " + (stages ? 1 : 0) + " 1 " + (way.startsWith("taken") ? "there" : "here") + " true", hit, way));
        }
    }

    /** The control: with the question at the usual order the hook runs on both threads. */
    @Test
    void askedInFrontOfTheOtherHeadsItIsAskedTwice(@TempDir Path dir) throws Exception {
        var hits = run(dir, false, false);
        for (String stage : new String[] {"minecraft:structure_references", "minecraft:features", "minecraft:initialize_light"}) {
            assertEquals("2 0 1 there true", hits.get("taken " + stage), hits.toString());
            assertEquals("1 0 1 here true", hits.get("left " + stage), hits.toString());
        }
    }

    private static Map<String, String> run(Path dir, boolean layers, boolean stages) throws Exception {
        Path root = dir.resolve("root"), log = dir.resolve("log.txt"), argFile = dir.resolve("args");
        put(root, "META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService", FixtureMixinService.Properties.class.getName());
        put(root, "layer.json", config("org.kylebeep.legacyconnector.mixin", layers ? "\"ChunkStatusGenerateLegacy1201Mixin\",\"ChunkStatusTasksLegacy1201Mixin\""
                : "\"ChunkStatusGenerateLegacy1201Mixin\""));
        put(root, "others.json", config(FIXTURES, "\"HandsOverMixin\",\"GameStageMixin\",\"OldModStageMixin\"" + (layers ? "" : ",\"AsksFirstMixin\"")
                + (stages ? ",\"OldModLambdaMixin\"" : "")));
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx768m\n-Dfixture.run=stages.Stages\n-Dstages.hooked=" + stages + "\n-Dmixin.service=" + FixtureMixinService.class.getName()
                + "\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, HurtRun.class.getName(), "layer.json", "others.json")
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(180, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        String out = Files.readString(log, StandardCharsets.UTF_8);
        assertTrue(out.contains("DONE"), out);
        Map<String, String> hits = new TreeMap<>();
        for (Matcher h = Pattern.compile("HIT ([^=]+)=(.*)").matcher(out); h.find();) hits.put(h.group(1), h.group(2).trim());
        return hits;
    }

    private static String config(String in, String mixins) {
        return "{\"package\":\"" + in + "\",\"compatibilityLevel\":\"JAVA_21\",\"mixins\":[" + mixins + "],\"injectors\":{\"defaultRequire\":1}}";
    }

    private static void put(Path root, String name, String text) throws Exception {
        Path file = root.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }
}
