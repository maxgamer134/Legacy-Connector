package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The packages a mod jar's classes in the game's packages were moved to, by the package a mod names. */
class ReflectionCompatMovedTest {
    @Test
    void byTheirNameInTheJar() {
        assertEquals(Map.of("net.minecraft.world", List.of("legacyconnector_extra.one.net.minecraft.world", "legacyconnector_extra.two.net.minecraft.world"),
                "root", List.of("legacyconnector_extra.one.root")), ReflectionCompat.movedPackages(Stream.of("net.minecraft.world",
                "legacyconnector_extra.two.net.minecraft.world", "legacyconnector_extra.one.root", "legacyconnector_extra.one.net.minecraft.world", "legacyconnector_extra.one")));
    }

    @Test
    void anAbsentClassIsStillAbsent() {
        assertThrows(ClassNotFoundException.class, () -> ReflectionCompat.forName("net.minecraft.world.NoSuchThing"));
        assertThrows(ClassNotFoundException.class, () -> ReflectionCompat.forName("NoSuchThing"));
    }
}
