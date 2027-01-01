package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Three ticks of an endless effect, run by the game itself with the mixins the layer lists for it: an old mod's potion sees a number that falls, the game's its entity's age. */
class EndlessTicksMixinTest {
    @Test
    void anOldPotionIsAskedWithTheNumberThatFalls(@TempDir Path dir) throws Exception {
        Path root = dir.resolve("root"), log = dir.resolve("log.txt"), argFile = dir.resolve("args");
        Path service = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(service.getParent());
        Files.writeString(service, FixtureMixinService.Properties.class.getName());
        String config;
        try (InputStream in = EndlessTicksMixinTest.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            config = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        List<String> layer = new ArrayList<>();
        for (Matcher m = Pattern.compile("\"(EndlessEffectTickLegacyMixin|VanillaSwapEffectTick1122Mixin)\"").matcher(config); m.find();) layer.add(m.group());
        Files.writeString(root.resolve("layer.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":" + layer + ",\"injectors\":{\"defaultRequire\":1}}");
        // the class path is longer than a Windows command line takes
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx768m\n-Dfixture.run=effects.EndlessTicks\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, HurtRun.class.getName(), "layer.json")
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(180, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        String out = Files.readString(log, StandardCharsets.UTF_8);
        assertTrue(out.contains("DONE"), out);
        Map<String, String> hits = new TreeMap<>();
        for (Matcher h = Pattern.compile("HIT ([^=]+)=(.*)").matcher(out); h.find();) hits.put(h.group(1), h.group(2).trim());
        String falls = "[2147483647, 2147483646, 2147483645] then 2147483644, to the game -1", five = "[5, 4, 3]";
        assertEquals(new TreeMap<>(Map.of("1.7.10", falls, "1.12.2", falls, "game", "[7777, 7777, 7777] then 2147483644, to the game -1",
                "1.7.10 of 5 ticks", five, "1.12.2 of 5 ticks", five, "game of 5 ticks", five, "view 1.7.10", "2147483644", "view 1.12.2", "2147483644")), hits);
    }
}
