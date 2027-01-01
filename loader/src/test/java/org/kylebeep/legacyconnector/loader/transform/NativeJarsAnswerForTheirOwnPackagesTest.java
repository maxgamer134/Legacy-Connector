package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A native jar answers for the packages it has classes in, not for everything that shares their first three segments. Legacy Connector Extras made the layer's
 * own classes "gone from an installed library": 1.13 to 1.20.1 mods had their calls to them stubbed and failed to load.
 */
class NativeJarsAnswerForTheirOwnPackagesTest {
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_16_5/migrate/EarlyMods1165";
    @TempDir
    Path dir;

    @AfterEach
    void noJars() {
        NativeClasses1201.setJars(List.of());
        NativeClasses1201.setPlainJars(List.of());
    }

    private Path jar(String name, String... classes) throws IOException {
        Path jar = dir.resolve(name);
        try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (String c : classes) {
                zip.putNextEntry(new ZipEntry(c + ".class"));
                zip.closeEntry();
            }
        }
        return jar;
    }

    @Test
    void extrasBesideTheLayer() throws IOException {
        NativeClasses1201.setJars(List.of(jar("extras.jar", "org/kylebeep/legacyconnector/extras/ExtrasMod", "org/kylebeep/legacyconnector/extras/groups/Groups")));
        assertNull(NativeClasses1201.presence(HELPER), "a helper of the layer");
        assertNull(NativeClasses1201.presence("legacyconnector/v1_20_1/net/minecraftforge/event/RegistryEvent$Register"), "a stand-in of the layer");
        assertEquals(true, NativeClasses1201.presence("org/kylebeep/legacyconnector/extras/ExtrasMod"));
    }

    @Test
    void twoModsOfOneAuthor() throws IOException {
        NativeClasses1201.setJars(List.of(jar("a.jar", "net/author/mods/alpha/Alpha", "net/author/mods/alpha/api/Settings"),
                jar("b.jar", "net/author/mods/beta/Beta", "net/author/mods/beta/common/Tools")));
        assertEquals(true, NativeClasses1201.presence("net/author/mods/beta/Beta"));
        assertEquals(false, NativeClasses1201.presence("net/author/mods/beta/Gone"), "really gone from an installed mod");
        assertEquals("net/author/mods/beta/common/Tools", NativeClasses1201.moved("net/author/mods/beta/api/Tools"), "moved inside its own mod");
        assertNull(NativeClasses1201.presence("net/author/mods/gamma/Gamma"), "the author's third mod is not installed: nothing is known");
        assertNull(NativeClasses1201.moved("net/author/mods/gamma/Settings"), "never a class of the same name in the author's other mod");
    }

    @Test
    void aModAndItsAddOnKeepTheWholePackage() throws IOException {
        NativeClasses1201.setJars(List.of(jar("mod.jar", "com/author/library/api/Api", "com/author/library/common/Thing"), jar("addon.jar", "com/author/library/addon/Addon")));
        assertEquals(false, NativeClasses1201.presence("com/author/library/old/Gone"), "the mod has the package's other parts");
        assertEquals("com/author/library/common/Thing", NativeClasses1201.moved("com/author/library/old/Thing"));
    }

    /** net/author/lib/api of the mod lib and net/author/mods/alpha of the mod alpha look alike; the jar's own mod id tells them apart. */
    @Test
    void aModWithOneFolderAnswersForItsWholePackage() throws IOException {
        byte[] toml = "[[mods]]\nmodId=\"my_lib\"\n".getBytes(StandardCharsets.UTF_8), json = "{\"id\":\"my-lib\"}".getBytes(StandardCharsets.UTF_8);
        for (var file : Map.of("META-INF/neoforge.mods.toml", toml, "fabric.mod.json", json).entrySet()) {
            byte[] mod = zip(Map.of(file.getKey(), file.getValue(), "net/author/mylib/api/Spell.class", new byte[0]));
            for (byte[] jar : List.of(mod, zip(Map.of("META-INF/jarjar/lib.jar", mod)))) {
                NativeClasses1201.setJars(List.of(Files.write(dir.resolve("lib.jar"), jar)));
                assertEquals(false, NativeClasses1201.presence("net/author/mylib/internals/Gone"), file.getKey());
                assertNull(NativeClasses1201.presence("net/author/other/Thing"));
            }
        }
        NativeClasses1201.setJars(List.of(Files.write(dir.resolve("alpha.jar"), zip(Map.of("META-INF/neoforge.mods.toml",
                "[[mods]]\nmodId=\"alpha\"\n".getBytes(StandardCharsets.UTF_8), "net/author/mods/alpha/Alpha.class", new byte[0])))));
        assertNull(NativeClasses1201.presence("net/author/mods/gamma/Gamma"));
        assertEquals(false, NativeClasses1201.presence("net/author/mods/alpha/Gone"));
    }

    private static byte[] zip(Map<String, byte[]> files) throws IOException {
        var out = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(out)) {
            for (var f : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(f.getKey()));
                zip.write(f.getValue());
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    @Test
    void aClassInAPlainLibraryJarIsThere() throws IOException {
        NativeClasses1201.setJars(List.of(jar("mod.jar", "com/author/library/api/Api", "com/author/library/common/Thing")));
        NativeClasses1201.setPlainJars(List.of(jar("library.jar", "com/author/library/core/Core")));
        assertEquals(true, NativeClasses1201.presence("com/author/library/core/Core"));
        assertEquals(false, NativeClasses1201.presence("com/author/library/core/Gone"));
    }

    /** A jar translated while the layer's classes counted as gone is translated again: what stands in the file beside it is another answer now. */
    @Test
    void aTranslationMadeWithTheWrongAnswerIsNotUsedAgain() throws IOException {
        NativeClasses1201.setJars(List.of(jar("extras.jar", "org/kylebeep/legacyconnector/extras/ExtrasMod")));
        Path deps = dir.resolve("mod.jar.deps.txt");
        Files.write(deps, List.of(TranslationDeps.HEADER, "native-presence\t" + HELPER + "\tfalse"));
        assertEquals("native-presence " + HELPER, TranslationDeps.mismatch(deps, NativeClasses1201::answer, null));
        Files.write(deps, List.of(TranslationDeps.HEADER, "native-presence\t" + HELPER + "\tnull"));
        assertNull(TranslationDeps.mismatch(deps, NativeClasses1201::answer, null), "one made with the right answer is");
    }
}
