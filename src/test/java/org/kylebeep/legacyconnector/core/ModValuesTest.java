package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The values a mod wrote into its annotation, as FML's container told them. */
class ModValuesTest {
    @Test
    void theCustomPropertiesAreThePairsOfTheAnnotation() {
        Map<String, String> none = Map.of();
        assertSame(none, ModValues.customProperties(Map.of("modid", "a"), none));
        assertEquals(Map.of("licence", "free", "home", "here"), ModValues.customProperties(
                Map.of("customProperties", List.of(Map.of("k", "licence", "v", "free"), Map.of("k", "home", "v", "here"))), none));
    }

    @Test
    void anEmptyFingerprintIsNotAMissingOne() {
        assertNull(ModValues.fingerprint(Map.of("modid", "a"), ""));
        assertEquals("", ModValues.fingerprint(Map.of("certificateFingerprint", ""), ""));
        assertEquals("ab", ModValues.fingerprint(Map.of("certificateFingerprint", "ab"), "ab"));
    }

    @Test
    void whetherAModCanBeSwitchedOff() {
        Map<String, Object> asked = Map.of("canBeDeactivated", true);
        assertEquals("YES", ModValues.disableable(asked, false));
        assertEquals("DEPENDENCIES", ModValues.disableable(asked, true));
        assertEquals("RESTART", ModValues.disableable(Map.of(), false));
        assertEquals("RESTART", ModValues.disableable(Map.of("canBeDeactivated", false), false));
        assertEquals("DEPENDENCIES", ModValues.disableable(Map.of(), true));
        for (String name : List.of("YES", "DEPENDENCIES", "RESTART")) {
            legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer.Disableable.valueOf(name);
            legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer.Disableable.valueOf(name);
        }
    }

    @Test
    void aRequirementIsReadFromTheDependencies() {
        assertTrue(ModValues.requires("after:b;required-after:a@[1.0,)", "a"));
        assertTrue(ModValues.requires("required-before: a", "a"));
        assertFalse(ModValues.requires("after:a;before:a", "a"));
        assertFalse(ModValues.requires("required-after:ab", "a"));
        assertFalse(ModValues.requires("", "a"));
    }
}
