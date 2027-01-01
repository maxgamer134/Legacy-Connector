package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.lang.module.ModuleFinder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

/** The 1.7.10 and the 1.12.2 jar of a mod read one config file with different defaults: what the player chose stays, whichever jar reads it next. */
class SharedConfigDefaultsTest {
    private final List<Path> made = new ArrayList<>();

    @SuppressWarnings("unchecked")
    private static Map<String, Object> records() throws ReflectiveOperationException {
        var f = ConfigDefaults.class.getDeclaredField("BY_FILE");
        f.setAccessible(true);
        return (Map<String, Object>) f.get(null);
    }

    /** The game ends; the next start knows what is on the disk. */
    private void startAgain() throws ReflectiveOperationException {
        ConfigDefaults.loaded();
        var store = ConfigDefaults.class.getDeclaredField("store");
        store.setAccessible(true);
        for (Object record : records().values()) made.add((Path) store.get(record));
        records().clear();
    }

    @AfterEach
    void noRecords() throws Exception {
        startAgain();
        for (Path p : made) Files.deleteIfExists(p);
    }

    /** One start with the mod's 1.7.10 jar: what it reads for its setting. */
    private boolean start1710(File file, boolean byDefault) throws ReflectiveOperationException {
        startAgain();
        var config = new legacyconnector.v1_7_10.net.minecraftforge.common.config.Configuration(file);
        boolean is = config.get("general", "Demon burning", byDefault).getBoolean();
        config.save();
        return is;
    }

    private boolean start1122(File file, boolean byDefault) throws ReflectiveOperationException {
        startAgain();
        var config = new legacyconnector.v1_12_2.net.minecraftforge.common.config.Configuration(file);
        boolean is = config.get("general", "Demon burning", byDefault).getBoolean();
        config.save();
        return is;
    }

    private static void choose(File file, boolean value) throws Exception {
        String text = Files.readString(file.toPath());
        assertTrue(text.contains("=" + !value), text);
        Files.writeString(file.toPath(), text.replace("=" + !value, "=" + value));
    }

    /** The player's value is the default of the 1.12.2 jar; a later release of that jar has the opposite one. */
    @Test
    void aValueTheOtherVersionsJarDidNotWriteDoesNotFollow(@TempDir Path dir) throws Exception {
        File file = dir.resolve("newrelease.cfg").toFile();
        assertFalse(start1710(file, false));
        choose(file, true);
        assertTrue(start1710(file, false));
        assertTrue(start1122(file, true));
        assertTrue(start1122(file, false), "the player's choice");
        assertTrue(start1710(file, false));

        file = dir.resolve("onedefault.cfg").toFile(); // both jars wrote the same default: nobody chose it, so it still follows
        assertFalse(start1710(file, false));
        assertFalse(start1122(file, false));
        assertTrue(start1122(file, true));
    }

    @Test
    void aValueThatIsTheOtherJarsDefaultStays(@TempDir Path dir) throws Exception {
        File file = dir.resolve("first1710.cfg").toFile();
        assertTrue(start1710(file, true));
        choose(file, false);
        for (int i = 0; i < 2; i++) {
            assertFalse(start1710(file, true));
            assertFalse(start1122(file, false));
        }
        assertFalse(start1710(file, true));

        file = dir.resolve("first1122.cfg").toFile();
        assertFalse(start1122(file, false));
        choose(file, true);
        for (int i = 0; i < 2; i++) {
            assertTrue(start1122(file, false));
            assertTrue(start1710(file, true));
        }
        assertTrue(start1122(file, false));
    }

    /** The one record a folder has from 0.6.3, or from any build until now: it holds the defaults of the jar that ran last. */
    @Test
    void theRecordOfBeforeChangesNothing(@TempDir Path dir) throws Exception {
        for (boolean chosen : new boolean[] {false, true}) {
            File file = dir.resolve("before-" + chosen + ".cfg").toFile();
            Files.writeString(file.toPath(), "# Configuration file\n\ngeneral {\n    B:\"Demon burning\"=" + chosen + "\n}\n");
            String path = file.getAbsoluteFile().toPath().normalize().toString();
            Path record = Path.of(System.getProperty("user.dir"), ".legacyconnector", "config-defaults", file.getName() + "-" + Integer.toHexString(path.hashCode()) + ".properties");
            made.add(record);
            Files.createDirectories(record.getParent());
            String text = "#Legacy Connector: defaults the config values were written with\ngeneral/Demon\\ burning=" + chosen + "\n";
            Files.writeString(record, text);

            // the player's value is the default of the jar that ran last, and the other jar starts first
            assertEquals(chosen, start1710(file, !chosen));
            assertEquals(chosen, start1122(file, chosen));
            assertEquals(chosen, start1710(file, !chosen));
            assertEquals(chosen, start1122(file, chosen));
            assertEquals(text, Files.readString(record), "a build of before finds its record as it was");

            // from then on a toggle nobody touched follows its own jar's default again
            File other = dir.resolve("untouched-" + chosen + ".cfg").toFile();
            assertEquals(chosen, start1710(other, chosen));
            assertEquals(!chosen, start1710(other, !chosen));
        }
    }

    /** Code of a mod's jar that opens a config. */
    public static final class Opens implements BiFunction<Function<String, String>, String, String> {
        @Override
        public String apply(Function<String, String> reader, String host) {
            return reader.apply(host);
        }
    }

    private static Class<?> inModule(Path dir, String name, String provenance) throws Exception {
        String type = Opens.class.getName(), entry = type.replace('.', '/') + ".class";
        Path jar = dir.resolve(name + ".jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar)); InputStream in = Opens.class.getClassLoader().getResourceAsStream(entry)) {
            out.putNextEntry(new ZipEntry(entry));
            out.write(in.readAllBytes());
            out.putNextEntry(new ZipEntry("META-INF/legacyconnector/provenance.json"));
            out.write(provenance.getBytes(StandardCharsets.UTF_8));
        }
        var boot = ModuleLayer.boot();
        return boot.defineModulesWithOneLoader(boot.configuration().resolve(ModuleFinder.of(jar), ModuleFinder.of(), List.of(name)), null).findLoader(name).loadClass(type);
    }

    /** 1.10.2 and 1.12.2 jars run on one shim: the version a jar was written for counts, not the one it is hosted as. */
    @Test
    @SuppressWarnings("unchecked")
    void theRecordBelongsToTheVersionTheJarWasWrittenFor(@TempDir(cleanup = CleanupMode.NEVER) Path dir) throws Exception {
        Class<?> older = inModule(dir, "oldermod", "{\"legacyVersion\": \"1.12.2\", \"sourceVersion\": \"1.10.2\"}");
        var opens = (BiFunction<Function<String, String>, String, String>) older.getDeclaredConstructor().newInstance();
        assertEquals("1.10.2", opens.apply(ConfigDefaults::reader, "1.12.2"));
        opens = (BiFunction<Function<String, String>, String, String>) inModule(dir, "hostedmod", "{\"legacyVersion\": \"1.12.2\"}").getDeclaredConstructor().newInstance();
        assertEquals("1.12.2", opens.apply(ConfigDefaults::reader, "1.12.2"));
        assertEquals("1.7.10", ConfigDefaults.reader("1.7.10"), "no mod on the stack");

        // a file the layer opens for a mod's @Config class
        File file = dir.resolve("annotated.cfg").toFile();
        var make = legacyconnector.v1_12_2.net.minecraftforge.common.config.Configuration.class.getDeclaredConstructor(File.class, String.class, boolean.class, Class.class);
        make.setAccessible(true);
        make.newInstance(file, null, false, older).get("general", "Demon burning", false);
        assertTrue(records().keySet().stream().anyMatch(k -> k.startsWith("1.10.2 ") && k.endsWith("annotated.cfg")), records().keySet().toString());
    }
}
