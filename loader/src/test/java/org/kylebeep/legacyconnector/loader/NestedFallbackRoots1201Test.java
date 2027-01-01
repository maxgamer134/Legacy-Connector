package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.transform.Mc1201Tables;

/**
 * A fallback library's own bundled plain jar (a math or parser library under META-INF/jarjar) belongs to the fallback: its package roots join the
 * fallback roots, so the table rows meant for callers of the native library's copy do not rename the fallback's classes away from it. A nested mod
 * (mods.toml) is a library of its own and adds none.
 */
class NestedFallbackRoots1201Test {
    private static byte[] jar(String... entries) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (String e : entries) {
                out.putNextEntry(new ZipEntry(e));
                out.write(new byte[] {1});
                out.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    @Test
    void aNestedPlainJarsClassesAreRootsAndANestedModsAreNot(@TempDir Path dir) throws Exception {
        Path outer = dir.resolve("lib.jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(outer))) {
            out.putNextEntry(new ZipEntry("META-INF/jarjar/math.jar"));
            out.write(jar("com/example/math/Variable.class", "com/example/math/parse/Parser.class", "META-INF/MANIFEST.MF"));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("META-INF/jarjar/mixinlib.jar"));
            out.write(jar("META-INF/mods.toml", "org/example/mixinlib/Api.class"));
            out.closeEntry();
        }
        try (ZipFile zip = new ZipFile(outer.toFile())) {
            assertEquals(Set.of("com/example/math/"), NativeLibraries1201.classRoots(zip, zip.getEntry("META-INF/jarjar/math.jar")));
            assertEquals(Set.of(), NativeLibraries1201.classRoots(zip, zip.getEntry("META-INF/jarjar/mixinlib.jar")));
        }
    }

    /**
     * A library class in a package of two segments: callers link the library's own, not the stand-in the tables name for callers of today's build. An original
     * Mekanism got the stand-in of its own mekanism.api.Coord4D, whose constructor takes other types.
     */
    @Test
    void aClassInAShortPackageKeepsItsOwnName(@TempDir Path dir) throws Exception {
        Path outer = dir.resolve("lib.jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(outer))) {
            out.putNextEntry(new ZipEntry("META-INF/jarjar/api.jar"));
            out.write(jar("mekanism/api/Coord4D.class", "mekanism/api/Coord4D$Inner.class", "mekanism/api/chemical/Chemical.class", "Plain.class"));
            out.closeEntry();
        }
        Set<String> roots;
        try (ZipFile zip = new ZipFile(outer.toFile())) {
            roots = NativeLibraries1201.classRoots(zip, zip.getEntry("META-INF/jarjar/api.jar"));
        }
        assertEquals(Set.of("mekanism/api/Coord4D", "mekanism/api/chemical/"), roots);
        String standIn = "org/kylebeep/legacyconnector/compat/mekanism/Coord4D";
        assertEquals(standIn, Mc1201Tables.classOf("mekanism/api/Coord4D"), "without the library");
        try {
            Mc1201Tables.setFallbackRoots(roots);
            for (String own : new String[] {"mekanism/api/Coord4D", "Lmekanism/api/Coord4D;", "mekanism/api/Coord4D$Inner"}) assertTrue(Mc1201Tables.ofFallbackLibrary(own), own);
            assertFalse(Mc1201Tables.ofFallbackLibrary("mekanism/api/Coord4DView"));
            assertFalse(standIn.equals(Mc1201Tables.classOf("mekanism/api/Coord4D")), "with it");
        } finally {
            Mc1201Tables.setFallbackRoots(Set.of());
        }
    }
}
