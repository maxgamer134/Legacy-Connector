package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * A NeoForge, FancyModLoader or event bus class of 20.2 to 20.6 that the host lacks needs a class row for every release that had it, when the layer has a
 * stand-in of it (under the Forge name) or another release has a row for it. Else a mod of the release left out finds nothing.
 */
class StandInRows120xTest {
    private static final Map<String, List<ForwardStage>> LINES = Map.of(
            "20.2", List.of(ForwardStage.G_1202),
            "20.4", List.of(ForwardStage.G_1203, ForwardStage.G_1204),
            "20.6", List.of(ForwardStage.G_1205, ForwardStage.G_1206));
    /** The packages NeoForge moved Forge's to; the longer prefixes come first. */
    private static final String[][] MOVES = {
            {"net/neoforged/neoforge/", "net/minecraftforge/"},
            {"net/neoforged/fml/", "net/minecraftforge/fml/"},
            {"net/neoforged/bus/", "net/minecraftforge/eventbus/"}};
    /** The repository root: a test runs in the loader project (Gradle) or at the root. */
    private static final Path ROOT = Files.isDirectory(Path.of("src", "main", "java", "legacyconnector")) ? Path.of("") : Path.of("..");
    private static final Path STAND_INS = ROOT.resolve(Path.of("src", "main", "java", "legacyconnector", "v1_20_1"));
    /** Written by tools/gen_neo202_classes.py. */
    private static final Path REMOVED = ROOT.resolve(Path.of("loader", "src", "test", "resources", "neoforge20-removed-classes.txt"));

    @Test
    void aRemovedClassWithAnAnswerHasItsRowInEveryRelease() throws IOException {
        assertTrue(Files.isDirectory(STAND_INS), STAND_INS.toAbsolutePath().toString());
        String list = Files.readString(REMOVED);
        var missing = new ArrayList<String>();
        for (String line : list.split("\n")) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] columns = line.trim().split("\t");
            boolean rowSomewhere = LINES.values().stream().flatMap(List::stream).anyMatch(stage -> Mc1201Tables.load(stage).classes.containsKey(columns[0]));
            if (!rowSomewhere && !hasStandIn(columns[0])) continue;
            for (String version : columns[1].split(",")) {
                for (ForwardStage stage : LINES.get(version)) {
                    if (!Mc1201Tables.load(stage).classes.containsKey(columns[0])) missing.add(columns[0] + " for NeoForge " + version);
                }
            }
        }
        assertEquals(List.of(), missing.stream().distinct().toList());
    }

    private static boolean hasStandIn(String neo) throws IOException {
        for (String[] move : MOVES) {
            if (!neo.startsWith(move[0])) continue;
            String[] names = (move[1] + neo.substring(move[0].length())).split("\\$");
            Path source = STAND_INS.resolve(names[0] + ".java");
            if (!Files.isRegularFile(source)) return false;
            if (names.length == 1) return true;
            String text = Files.readString(source);
            return Pattern.compile("\\b(class|interface|enum|record)\\s+" + names[names.length - 1] + "\\b").matcher(text).find();
        }
        return false;
    }
}
