package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * NeoForge's {@code FakePlayer} as the real Mixin makes it from what {@code LegacyMixinPlugin} itself hands out (a mixin its list lacks is not applied here
 * either), asked to sit down and to open menus in a JVM of its own ({@link FakePlayers1201Run}).
 */
class FakePlayers1201MixinTest {
    private static final String FAKE = "net.neoforged.neoforge.common.util.FakePlayer";
    /** Seat asked, what openMenu answered, whether its menu is open then, tasks that wait, whether the player has its own menu after them; the same of a horse's. */
    private static final String REFUSES = "seat=false menu=OptionalInt.empty open=false waits=0 own=true horse=false waits=0 own=true",
            SITS = "seat=true menu=OptionalInt.empty open=false waits=0 own=true horse=false waits=0 own=true",
            ALL = "seat=true menu=OptionalInt[1] open=true waits=1 own=true horse=true waits=1 own=true";

    @TempDir
    static Path dir;
    private static List<String> out;

    @BeforeAll
    static void apply() throws Exception {
        Path root = root(dir), fake = root.resolve(FAKE.replace('.', '/') + ".class"), made = dir.resolve("FakePlayer.class");
        Files.writeString(root.resolve("guarded.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"plugin\":\"org.kylebeep.legacyconnector.mixinplugin.LegacyMixinPlugin\","
                + "\"required\":true,\"compatibilityLevel\":\"JAVA_21\",\"mixins\":[],\"injectors\":{\"defaultRequire\":1}}");
        run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), made.toString(), "guarded.json", FAKE);
        Files.createDirectories(fake.getParent());
        Files.move(made, fake);
        out = run(dir, "ask", root, "-Dfile.encoding=UTF-8", FakePlayers1201Run.class.getName(), dir.resolve("mods").toString());
    }

    @Test
    void oneNobodyMarkedKeepsNeoForgesRefusals() {
        has("unmarked " + REFUSES);
    }

    /** The same calls as an old mod's translated code makes: {@code FakePlayers1201.ofOldMod} is behind all three rows. */
    @Test
    void anOldModsSitsAndOpensMenusThatAreClosedAfterwards() {
        has("oldMod " + ALL);
    }

    /** Forge's of 1.7.10 and 1.12.2 opened nothing. */
    @Test
    void oneOfThe1710And1122LayersOnlySits() {
        has("seated " + SITS);
    }

    @Test
    void aClassOfItsOwnTellsWhoseItIs() {
        has("oldClass " + ALL);
        has("newClass " + REFUSES);
    }

    private static void has(String line) {
        assertTrue(out.contains(line), () -> line + " expected in " + String.join(" | ", out));
    }

    static Path root(Path dir) throws Exception {
        Path root = dir.resolve("root"), services = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(services.getParent());
        Files.writeString(services, FixtureMixinService.Properties.class.getName());
        return root;
    }

    /** Runs a class with {@code root} in front of this JVM's class path; its lines. */
    static List<String> run(Path dir, String name, Path root, String option, String... main) throws Exception {
        Path log = dir.resolve(name + ".txt"), argFile = dir.resolve(name + ".args");
        // the class path is longer than a Windows command line takes
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx768m\n" + option + "\n-cp\n\"" + cp + "\"\n");
        List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile));
        command.addAll(List.of(main));
        Process p = new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(120, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), Files.readString(log, StandardCharsets.UTF_8));
        return Files.readAllLines(log);
    }
}
