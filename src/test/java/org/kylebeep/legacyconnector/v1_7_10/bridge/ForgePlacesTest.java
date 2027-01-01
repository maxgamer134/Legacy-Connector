package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.transform.CoremodHookScan;

/** A place in a class of Forge's own gets hooks only when the scan shows that class to the coremods. */
class ForgePlacesTest {
    @Test
    void everyClassOfForgesWithAPlaceIsShownToTheCoremods() throws Exception {
        Pattern key = Pattern.compile("\"((?:net/minecraftforge|cpw/mods)/[\\w/$]+)\\.[\\w$]+\\(");
        Set<String> places = new TreeSet<>(), missing = new TreeSet<>();
        try (var files = Files.walk(Path.of("src/main/java/org/kylebeep/legacyconnector"))) {
            for (Path file : files.filter(f -> f.getFileName().toString().startsWith("Coremod")).toList()) {
                for (var m = key.matcher(Files.readString(file)); m.find();) places.add(m.group(1));
            }
        }
        assertTrue(places.contains("net/minecraftforge/client/model/ModelLoader"), places.toString());
        for (String place : places) {
            if (!CoremodHookScan.forgeClasses("1.12.2").contains(place) && !CoremodHookScan.forgeClasses("1.7.10").contains(place)) missing.add(place);
        }
        assertEquals(Set.of(), missing);
    }
}
