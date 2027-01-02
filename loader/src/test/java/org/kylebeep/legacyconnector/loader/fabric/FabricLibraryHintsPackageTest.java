package org.kylebeep.legacyconnector.loader.fabric;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A library a mod uses without naming it is said to the player by its name, under the package of its older releases too. */
class FabricLibraryHintsPackageTest {
    @Test
    void namesTheShieldLibraryByItsOlderPackage(@TempDir Path dir) throws Exception {
        Path jar = dir.resolve("shields.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("a/Shield.class"));
            out.write("com/github/crimsondawn45/fabricshieldlib/lib/object/FabricBannerShieldItem".getBytes(StandardCharsets.US_ASCII));
        }
        var found = FabricLibraryHints.uses(jar, null);
        assertTrue(FabricLibraryHints.PACKAGES.stream().anyMatch(l -> l.name().equals("Fabric Shield Lib") && found.contains(l.prefix())), found.toString());
    }

    private static final String LIBRARY = "com/github/crimsondawn45/fabricshieldlib/lib/object/FabricBannerShieldItem";

    /** A constant of the class pool, as {@code isModLoaded("fabricshieldlib")} leaves it. */
    private static final String ASKS = "\u0001\u0000\u000ffabricshieldlib";

    private static java.util.Set<String> uses(Path jar, java.util.Map<String, String> files) throws Exception {
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            for (var f : files.entrySet()) {
                out.putNextEntry(new ZipEntry(f.getKey()));
                out.write(f.getValue().getBytes(StandardCharsets.ISO_8859_1));
            }
        }
        return FabricLibraryHints.uses(jar, null);
    }

    /** A mod that uses the library only when it is there runs without it and is not left out. */
    @Test
    void aLibraryUsedOnlyBehindACheckIsNotNeeded(@TempDir Path dir) throws Exception {
        assertTrue(uses(dir.resolve("compat.jar"), java.util.Map.of("a/compat/Shields.class", LIBRARY, "a/Main.class", "a/compat/Shields")).isEmpty());
        assertTrue(uses(dir.resolve("asked.jar"), java.util.Map.of("a/Shields.class", LIBRARY, "a/Main.class", "a/Shields " + ASKS)).isEmpty());
        assertTrue(uses(dir.resolve("mixin.jar"), java.util.Map.of("a/mixin/ShieldMixin.class", LIBRARY,
                "a.mixins.json", "{\"package\":\"a.mixin\",\"required\":false,\"mixins\":[\"ShieldMixin\"]}")).isEmpty());
    }

    @Test
    void aLibraryUsedByTheModItselfIsNeeded(@TempDir Path dir) throws Exception {
        assertFalse(uses(dir.resolve("plain.jar"), java.util.Map.of("a/Items.class", LIBRARY, "a/Main.class", "a/Items")).isEmpty());
        assertFalse(uses(dir.resolve("both.jar"), java.util.Map.of("a/compat/Shields.class", LIBRARY, "a/Items.class", LIBRARY)).isEmpty());
        assertFalse(uses(dir.resolve("required.jar"), java.util.Map.of("a/mixin/ShieldMixin.class", LIBRARY,
                "a.mixins.json", "{\"package\":\"a.mixin\",\"required\":true}")).isEmpty());
    }
}
