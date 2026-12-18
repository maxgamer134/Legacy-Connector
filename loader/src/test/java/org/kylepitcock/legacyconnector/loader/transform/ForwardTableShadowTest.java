package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * A class table of a forward stage ({@code mc-classes.tsv}, {@code forge-classes.tsv}) is read into a map, and a later row of the same old name
 * replaces an earlier one. A generated row ({@code gen}) and a hand row ({@code hand}) of the same old name in one stage leave one of them dead:
 * a gen row after the hand row silently turned the 1.16.5 stand-ins of {@code TickableBlockEntity} and {@code AlphaStateShard} off. The merge
 * of generated tables ({@code version_index.py merge_stage}) drops a gen row that a hand row covers; this test keeps hand edits to that rule.
 */
class ForwardTableShadowTest {
    private static final Path FORWARD = Path.of("src", "main", "resources", "legacyconnector", "forward");

    @Test
    void noGeneratedRowShadowsAHandRow() throws IOException {
        List<String> problems = new ArrayList<>();
        try (Stream<Path> stages = Files.list(FORWARD)) {
            for (Path stage : stages.filter(Files::isDirectory).sorted().toList()) {
                for (String table : List.of("mc-classes.tsv", "forge-classes.tsv")) {
                    Path file = stage.resolve(table);
                    if (Files.isRegularFile(file)) check(file, problems);
                }
            }
        }
        assertTrue(problems.isEmpty(), "gen rows and hand rows of the same class in one stage (drop the gen row):\n" + String.join("\n", problems));
    }

    private static void check(Path file, List<String> problems) throws IOException {
        Map<String, String> kindOf = new HashMap<>();
        List<String> lines = Files.readAllLines(file);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] f = line.split("\t", -1);
            if (f.length < 3) continue;
            String kind = f[2].strip();
            if (!kind.equals("gen") && !kind.equals("hand")) continue;
            String before = kindOf.putIfAbsent(f[0], kind);
            if (before != null && !before.equals(kind)) {
                problems.add(FORWARD.relativize(file) + ":" + (i + 1) + " " + f[0] + " (" + before + " and " + kind + ")");
            }
        }
    }
}
