package org.kylebeep.legacyconnector.compat.tinkers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The lines under the title of an add-on tool's panel. */
class ToolPanel1122Test {
    @BeforeAll
    static void game() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static final Function<String, List<String>> WHOLE = List::of;
    private static final ToolPanel1122.Content KATANA = new ToolPanel1122.Content("Katana",
            List.of("Durability: 277/277", "Attack: 7", "Modifiers: 3"), "Traits", List.of("Magnetic", "Sharp"));

    @Test
    void theToolsLinesComeFirstThenItsTraits() {
        assertEquals(List.of("Durability: 277/277", "Attack: 7", "Modifiers: 3", "", "\u00a7nTraits", "Magnetic", "Sharp"),
                ToolPanel1122.lines(KATANA, WHOLE, 16));
    }

    @Test
    void aLongLineIsWrapped() {
        Function<String, List<String>> halves = s -> s.startsWith("Durability") ? List.of("Durability:", "277/277") : List.of(s);
        assertEquals(List.of("Durability:", "277/277", "Attack: 7"), ToolPanel1122.lines(KATANA, halves, 16).subList(0, 3));
    }

    @Test
    void whatDoesNotFitIsCutAndSaysSo() {
        assertEquals(List.of("Durability: 277/277", "Attack: 7", "Modifiers: 3", "..."), ToolPanel1122.lines(KATANA, WHOLE, 4));
        assertEquals(7, ToolPanel1122.lines(KATANA, WHOLE, 7).size());
    }

    @Test
    void aLongListIsWrittenSmallerUntilItFits() {
        for (int traits : new int[] {2, 9, 10, 14, 15, 23, 24, 30, 31, 60}) { // 3 lines, a blank one and the heading come before them
            List<Integer> widths = new ArrayList<>();
            var text = ToolPanel1122.fit(new ToolPanel1122.Content("Katana", KATANA.information(), "Traits", Collections.nCopies(traits, "Sharp")), (line, width) -> {
                widths.add(width);
                return List.of(line);
            });
            float size = traits <= 9 ? 1 : traits <= 14 ? 0.75F : traits <= 23 ? 0.5F : 0.4F;
            assertEquals(size, text.size(), traits + " traits");
            assertEquals((int) (115 / size), widths.get(widths.size() - 1), traits + " traits");
            assertEquals(Math.min(5 + traits, 35), text.lines().size(), traits + " traits");
            assertEquals(traits <= 30 ? "Sharp" : "...", text.lines().get(text.lines().size() - 1), traits + " traits");
        }
    }
}
