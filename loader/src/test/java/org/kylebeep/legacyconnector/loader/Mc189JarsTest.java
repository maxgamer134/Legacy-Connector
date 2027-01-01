package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.*;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.mapping.ForwardRenames;

/** 1.8.9 as a source version: how a declared version reads, the toggle and the forward table chain. */
class Mc189JarsTest {
    @BeforeEach
    @AfterEach
    void reset() {
        System.clearProperty(Mc189Jars.PROPERTY);
        Mc189Jars.configure(new Properties());
    }

    @Test
    void declaredVersions() {
        assertEquals(Boolean.TRUE, Mc189Jars.declares18("[1.8.9]"));
        assertEquals(Boolean.TRUE, Mc189Jars.declares18("1.8.9"));
        assertEquals(Boolean.TRUE, Mc189Jars.declares18("1.8"));
        assertEquals(Boolean.TRUE, Mc189Jars.declares18("[1.8,1.9)"), "the range stops before 1.9");
        assertEquals(Boolean.TRUE, Mc189Jars.declares18("[1.8.8,1.8.9]"));
        assertEquals(Boolean.FALSE, Mc189Jars.declares18("[1.8,1.12.2]"), "a range that includes 1.9 or newer runs as the newer one");
        assertEquals(Boolean.FALSE, Mc189Jars.declares18("[1.12.2]"));
        assertEquals(Boolean.FALSE, Mc189Jars.declares18("1.9.4"));
        assertEquals(Boolean.FALSE, Mc189Jars.declares18("1.11.2"));
        assertNull(Mc189Jars.declares18(null));
        assertNull(Mc189Jars.declares18("[1.7.10]"));
    }

    @Test
    void toggle() {
        assertTrue(Mc189Jars.enabled());
        Properties p = new Properties();
        p.setProperty(Mc189Jars.CONFIG_KEY, "false");
        Mc189Jars.configure(p);
        assertFalse(Mc189Jars.enabled());
        System.setProperty(Mc189Jars.PROPERTY, "true");
        assertTrue(Mc189Jars.enabled(), "the system property wins");
    }

    @Test
    void sourceVersionIsHostedAs1122() {
        assertEquals(LegacyVersion.V1_12_2, LegacyVersion.V1_8_9.family());
        assertEquals(LegacyVersion.V1_12_2, LegacyVersion.V1_8_9.forward());
        assertEquals("legacyconnector/v1_12_2/", LegacyVersion.V1_8_9.linkPrefix());
        assertFalse(LegacyVersion.V1_8_9.numericIds());
        assertTrue(LegacyVersion.V1_8_9.isSourceOn1122());
        assertTrue(LegacyVersion.V1_11_2.isSourceOn1122());
        assertFalse(LegacyVersion.V1_12_2.isSourceOn1122());
        assertEquals("1.8.9", LegacyVersion.V1_8_9.forwardTableIds().get(LegacyVersion.V1_8_9.forwardTableIds().size() - 1));
        assertTrue(LegacyVersion.V1_8_9.forwardTableIds().contains("1.11.2"), "the 1.11.2 stage is part of the chain");
    }

    @Test
    void theBirchGeneratorHasIts1122Name() {
        // left to the synthesizer it is no WorldGenerator, and a method that keeps it in such a variable does not verify (TragicMC, #848)
        assertEquals("net/minecraft/world/gen/feature/WorldGenBirchTree",
                ForwardRenames.forVersion(LegacyVersion.V1_8_9).get("net/minecraft/world/gen/feature/WorldGenForest"));
    }

    @Test
    void classRenameTargetsExistInTheShim() throws Exception {
        Set<String> shim = new HashSet<>();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("legacyconnector/legacy/1.12.2/hierarchy.txt")) {
            assertNotNull(in);
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                int sp = line.indexOf(' ');
                if (sp > 0) shim.add(line.substring(0, sp));
            }
        }
        for (var e : ForwardRenames.forVersion(LegacyVersion.V1_8_9).entrySet()) {
            if (!e.getValue().startsWith("mezz/jei/")) assertTrue(shim.contains(e.getValue()), e.getKey() + " -> " + e.getValue() + " is not a 1.12.2 class");
        }
    }
}
