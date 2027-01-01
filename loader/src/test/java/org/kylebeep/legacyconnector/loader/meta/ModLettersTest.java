package org.kylebeep.legacyconnector.loader.meta;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;

/** The runtime reads an obfuscated name in a mod's string by the release the mod was compiled for, which the metadata names. */
class ModLettersTest {
    private static String letters(LegacyVersion version, LegacyVersion source, String neighbour, char side) {
        LegacyJar jar = new LegacyJar(Path.of("x.jar"));
        jar.version = version;
        jar.sourceVersion = source;
        jar.neighbour = neighbour;
        jar.notchSide = side;
        return ModMetadataGenerator.letters(jar);
    }

    @Test
    void aRenamedJarKeepsTheLettersOfItsRelease() {
        assertEquals("1.2.5", letters(LegacyVersion.V1_4_7, LegacyVersion.V1_2_5, null, 'c'));
        assertEquals("1.2.5/server", letters(LegacyVersion.V1_4_7, LegacyVersion.V1_2_5, null, 's'));
        assertEquals("1.2.3", letters(LegacyVersion.V1_4_7, LegacyVersion.V1_2_5, "1.2.3", 'c'));
        assertEquals("1.3.2", letters(LegacyVersion.V1_4_7, LegacyVersion.V1_3_2, null, 'c'));
        assertEquals("1.5.1", letters(LegacyVersion.V1_5_2, null, "1.5.1", 'c'));
    }

    @Test
    void aJarOfTheVersionItIsHostedAsHasNone() {
        assertNull(letters(LegacyVersion.V1_4_7, null, null, 'c'));
        assertNull(letters(LegacyVersion.V1_7_10, LegacyVersion.V1_7_2, null, 'c'));
        assertNull(letters(LegacyVersion.V1_12_2, LegacyVersion.V1_10_2, null, 'c'));
    }
}
