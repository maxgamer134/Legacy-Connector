package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A 1.20.1 mod's hooks on the amount of {@code actuallyHurt}, applied by the real Mixin beside the layer's own, and hits through the game's code. The expected
 * numbers are Forge 1.20.1's order (hurt event, armor, enchantments, absorption, damage event) for hits of 10 on a mob whose armor takes half and whose enchantments take 1.
 */
class HurtAmountMixinTest {
    private static final String FIXTURE = "org/kylebeep/legacyconnector/mixinplugin/late/hurt/mixins/";

    @Test
    void whatAnOldModMakesOfTheAmountCountsFromThere(@TempDir Path dir) throws Exception {
        Map<String, String> want = new LinkedHashMap<>();
        want.put("plain", "4.0");
        want.put("head", "1.5"); // 5, 2.5, 1.5
        want.put("call", "1.5");
        want.put("armor", "1.5"); // 10, 5, 2.5, 1.5
        want.put("magic", "2.0"); // 10, 5, 4, 2
        want.put("listener", "2.5 saw 5.0"); // 5, 7, 3.5, 2.5
        want.put("damageListener", "3.5 saw 1.5");
        want.put("cancelled", "0.0"); // still a hit
        want.put("nothing", "0.0");
        want.put("read", "4.0"); // the variable after the enchantments, where 1.20.1 recorded the hit
        want.put("hurtTime1.0", "2.0"); // 6 above the first hit of 4, 3, 2
        want.put("hurtTime0.5", "0.5"); // 3, 1.5, 0.5
        want.put("hearts", "0.5 left 0.0");
        want.put("direct", "1.5");
        want.put("halving", "1.5");
        want.put("halvingHead", "0.25");
        want.put("twice", "3.0");
        want.put("modern", "2.0"); // 6, 3, 2: the container's change stays
        want.put("player1.0", "4.0 read 4.0");
        want.put("player0.5", "1.5 read 1.5");
        want.put("deathSound", "[sound, played, die] [sound, die] [die]"); // the first hit; one in the pause after another; the same on a 1.21.1 mob
        want.put("breath", "false true false");
        want.put("packs", "folder.item=true folder.items=true zip.item=true zip.items=true, before false true false true"); // an old data pack in the world's folder
        Map<String, String> hits = hits(dir, true);
        want.entrySet().removeIf(e -> e.getValue().equals(hits.get(e.getKey())) && hits.remove(e.getKey()) != null);
        assertEquals(text(want), text(hits), "only the lines that differ");
    }

    /** Without an old mod's mixin or class every hit is NeoForge's, also that of a mob which passes on an amount NeoForge does not read. */
    @Test
    void hitsNoOldModTouchesStayNeoForges(@TempDir Path dir) throws Exception {
        Map<String, String> hits = hits(dir, false);
        for (String same : List.of("plain", "head", "call", "armor", "magic", "direct", "halving", "halvingHead")) assertEquals("4.0", hits.get(same), same + " " + hits);
        assertEquals("2.0", hits.get("hurtTime1.0"), hits.toString());
        assertEquals("2.0", hits.get("modern"), hits.toString());
        assertEquals("5.0", hits.get("twice"), hits.toString()); // 10, 5, 4, and then what the container still holds: 4, 2, 1
        assertEquals("4.0 read 0.0", hits.get("player1.0"), hits.toString());
    }

    private static String text(Map<String, String> hits) {
        return String.join("\n", hits.entrySet().stream().map(Object::toString).toList());
    }

    private static Map<String, String> hits(Path dir, boolean oldMod) throws Exception {
        Path root = dir.resolve("root"), jar = dir.resolve("jar"), log = dir.resolve("log.txt"), argFile = dir.resolve("args");
        put(root, "META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService", FixtureMixinService.Properties.class.getName());
        String config;
        try (InputStream in = HurtAmountMixinTest.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            config = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        List<String> layer = new ArrayList<>();
        Matcher m = Pattern.compile("\"\\w*(HurtEvents1201Mixin|DamageContainer\\w*Mixin|DeathSound1201Mixin|MobTypeLegacy1201Mixin|FolderPacksOldData1201Mixin)\"").matcher(config);
        while (m.find()) layer.add(m.group());
        assertTrue(layer.size() >= 4, layer.toString());
        put(root, "layer.json", "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"plugin\":\"org.kylebeep.legacyconnector.mixinplugin.LegacyMixinPlugin\","
                + "\"compatibilityLevel\":\"JAVA_21\",\"mixins\":" + layer + ",\"injectors\":{\"defaultRequire\":1}}");
        put(jar, "META-INF/legacyconnector/provenance.json", "{\"mods\":[{\"id\":\"oldmod\"}]}");
        put(jar, "oldmod.json", "{\"package\":\"" + FIXTURE.replace('/', '.').replaceFirst("\\.$", "") + "\",\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"OldModMixin\",\"OldModPlayerMixin\"],\"injectors\":{\"defaultRequire\":1}}");
        // the class path is longer than a Windows command line takes
        String cp = (root + File.pathSeparator + jar + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx768m\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
        List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, HurtRun.class.getName(), "layer.json"));
        if (oldMod) command.add("oldmod.json");
        Process p = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(180, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        String out = Files.readString(log, StandardCharsets.UTF_8);
        assertTrue(out.contains("DONE"), out);
        Map<String, String> hits = new LinkedHashMap<>();
        for (Matcher h = Pattern.compile("HIT ([^=]+)=(.*)").matcher(out); h.find();) hits.put(h.group(1), h.group(2).trim());
        return hits;
    }

    private static void put(Path root, String name, String text) throws Exception {
        Path file = root.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }
}
