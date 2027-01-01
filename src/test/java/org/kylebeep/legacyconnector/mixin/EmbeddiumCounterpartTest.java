package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Embeddium is Sodium's older branch under other class names: a hook in Sodium has one there too, or a reason why it needs none. */
class EmbeddiumCounterpartTest {
    /** Classes that name Sodium and need nothing for Embeddium, with the reason. */
    private static final Map<String, String> REASONS = Map.of(
            "SodiumSectionRevisitMixin", "Embeddium's list of sections has no state for one that waits for a running build",
            "SodiumMeshingDrawnAirMixin", "Embeddium leaves out only air that is drawn as nothing",
            "SodiumFluidSideMixin", "Embeddium asks the level for the neighbour's fluid, and EmbeddiumSliceHeldFluidMixin answers",
            "SodiumSectionLists", "Embeddium has the old collector itself, the loader leads mods to it (EmbeddiumNames1201)",
            "FusionModelParts", "renderInContext is for Embeddium, called by EmbeddiumModelPartsMixin",
            "FusionQuadTint", "EmbeddiumQuadTintMixin asks its method for Embeddium");

    @Test
    void everyHookInSodiumHasOneInEmbeddiumOrAReason() throws IOException {
        Path main = Path.of("src/main/java");
        String config = Files.readString(Path.of("src/main/resources/legacyconnector.embeddium.mixins.json"));
        Pattern sodium = Pattern.compile("net[./]caffeinemc[./]mods[./]sodium");
        var missing = new TreeSet<String>();
        var idle = new TreeSet<>(REASONS.keySet());
        int found = 0;
        try (var files = Files.walk(main)) {
            for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
                String text = Files.readString(file), name = file.getFileName().toString().replace(".java", "");
                if (!sodium.matcher(text).find()) continue;
                found++;
                if (REASONS.containsKey(name)) idle.remove(name);
                else if (!config.contains('"' + name.replaceFirst("^Sodium", "Embeddium") + '"') && !text.contains("org.embeddedt.embeddium")) missing.add(name);
            }
        }
        assertTrue(found > 15, "read the classes that name Sodium (" + found + ")");
        assertEquals(new TreeSet<>(), missing, "a hook in Sodium with neither a counterpart for Embeddium nor a reason");
        assertEquals(new TreeSet<>(), idle, "reasons for classes that no longer name Sodium");
    }
}
