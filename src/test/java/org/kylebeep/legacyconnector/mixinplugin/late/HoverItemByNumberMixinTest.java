package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Texts with an item's tooltip as 1.7.10 wrote it, read as {@code /tellraw} reads them, with the layer's mixin, applied by the real Mixin, in the game's
 * {@code HoverEvent}, in a JVM of its own ({@link HoverItemByNumberRun}).
 */
class HoverItemByNumberMixinTest {
    @TempDir
    Path dir;
    private final Map<Path, byte[]> kept = new LinkedHashMap<>();

    @Test
    void theGameReadsAnItemByItsNumber() throws Exception {
        Path root = Files.createDirectories(dir.resolve("root"));
        String[] readers = listed("HoverItemOld"); // all that read the old forms, in the layer's order
        config(root, "hover.json", readers);
        apply(root, "hover.json", "net.minecraft.network.chat.HoverEvent$ItemStackInfo");
        keep();
        List<String> out = run("hover", root, "-Dfile.encoding=UTF-8", HoverItemByNumberRun.class.getName());
        // the game's own form first
        has(out, "by name: x minecraft:stick 2 null");
        // what componentToJson writes: still the old text for an old reader, and the game reads it too
        has(out, "old reader: 280 3 1 b");
        has(out, "written: x minecraft:stick 3 {a:1,l:[\"a\",\"b\"]}");
        has(out, "written, sent: x minecraft:stick 3 {a:1,l:[\"a\",\"b\"]}");
        // what mods and commands wrote themselves
        has(out, "number only: x minecraft:stick 1 null");
        has(out, "as a text: x minecraft:stick 2 null");
        has(out, "many: x minecraft:stick 99 null");
        has(out, "many, sent: x minecraft:stick 99 null");
        has(out, "many by name: x minecraft:stick 99 {a:1}");
        has(out, "many by name, sent: x minecraft:stick 99 {a:1}");
        has(out, "contents: x minecraft:stick 2 {a:1}");
        has(out, "contents, sent: x minecraft:stick 2 {a:1}");
        assertEquals(1, readers.length, "one reader of the old forms: " + List.of(readers));
        // nothing the game refuses otherwise comes through
        for (String no : new String[] {"no such name", "no such number", "no item", "no nbt"}) has(out, no + ": refused");
    }

    private void apply(Path root, String config, String target) throws Exception {
        Path made = dir.resolve("made.class"), to = root.resolve(target.replace('.', '/') + ".class");
        run("apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), made.toString(), config, target);
        kept.put(to, Files.readAllBytes(made));
    }

    /** The classes on the class path from now on; not earlier, or the next one would be made with them. */
    private void keep() throws Exception {
        for (var made : kept.entrySet()) {
            Files.createDirectories(made.getKey().getParent());
            Files.write(made.getKey(), made.getValue());
        }
    }

    private static void has(List<String> out, String line) {
        assertTrue(out.contains(line), () -> line + " expected in " + String.join(" | ", out));
    }

    private List<String> run(String name, Path root, String option, String... main) throws Exception {
        Path log = dir.resolve(name + ".txt"), argFile = dir.resolve(name + ".args");
        // the class path is longer than a Windows command line takes
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx512m\n" + option + "\n-cp\n\"" + cp + "\"\n");
        var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile));
        command.addAll(List.of(main));
        Process p = new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(120, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), Files.readString(log, StandardCharsets.UTF_8));
        return Files.readAllLines(log);
    }

    /** The layer's mixins whose names start so, in the order of its list. */
    private static String[] listed(String start) throws Exception {
        try (var in = FixtureMixinService.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            String layer = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return java.util.regex.Pattern.compile("\"(" + start + "\\w*)\"").matcher(layer).results().map(m -> m.group(1)).toArray(String[]::new);
        }
    }

    /** The config of the test holds what the layer's own lists. */
    private static void config(Path root, String name, String... mixins) throws Exception {
        String layer;
        try (var in = FixtureMixinService.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            layer = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (String mixin : mixins) assertTrue(layer.contains("\"" + mixin + "\""), mixin + " is not listed");
        Path services = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(services.getParent());
        Files.writeString(services, FixtureMixinService.Properties.class.getName());
        Files.writeString(root.resolve(name), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"" + String.join("\",\"", mixins) + "\"],\"injectors\":{\"defaultRequire\":1}}");
    }
}
