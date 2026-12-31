package org.kylebeep.legacyconnector.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.SpecialChars;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.compat.jade.WailaParts.Given;
import org.kylebeep.legacyconnector.compat.jade.WailaParts.Part;

/** Waila's columns stand in the same place in its head, body and tail. */
class WailaPartsTest {
    private static final String TAB = SpecialChars.TAB;

    /** One pixel a letter, marks none. */
    private static int width(String text) {
        return SpecialChars.patternWaila.matcher(SpecialChars.patternTab.matcher(text).replaceAll("")).replaceAll("").length();
    }

    private static Given lines(String... lines) {
        return new Given(List.of(lines), List.of());
    }

    @Test
    void oneColumnForTheThreeParts() {
        var given = Map.of(Part.HEAD, lines("a" + TAB + "1"), Part.BODY, lines("longest" + TAB + "2"), Part.TAIL, lines("abc" + TAB + "3"));
        List<Part> asked = new ArrayList<>();
        var parts = new WailaParts(part -> {
            asked.add(part);
            return given.get(part);
        }, part -> List.of(), WailaPartsTest::width);
        assertEquals(List.of(Part.HEAD, Part.BODY, Part.TAIL), asked);
        // the second column begins 8 behind the widest first one, 7 + 8 = 15
        int[] gaps = {14, 8, 12};
        for (Part part : Part.values()) assertEquals(gaps[part.ordinal()], parts.columns().of(parts.of(part).lines().get(0)).get(1).gap(), part.name());
    }

    @Test
    void aLineAtTheRightEndsWhereTheWidestShownLineEnds() {
        var body = lines(SpecialChars.ALIGNRIGHT + "ab");
        // a name nobody changed is on the screen all the same, the ids below it are not
        var parts = new WailaParts(part -> part == Part.BODY ? body : Given.NOTHING, part -> part == Part.HEAD ? List.of("0123456789", "[1:0] | a very long line") : List.of(),
                WailaPartsTest::width);
        assertEquals(List.of(new WailaColumns.Piece(8, "ab")), parts.columns().of(body.lines().get(0)));
        var head = new Given(List.of("0123456789", "[1:0] | a very long line"), List.of("0123456789", "[1:0] | a very long line"));
        parts = new WailaParts(part -> part == Part.BODY ? body : part == Part.HEAD ? head : Given.NOTHING, part -> List.of(), WailaPartsTest::width);
        assertEquals(List.of(new WailaColumns.Piece(8, "ab")), parts.columns().of(body.lines().get(0)));
    }

    @Test
    void aRendererThatCannotMeasureGetsNoRoom() {
        String drawn = SpecialChars.getRenderString("broken", "1");
        var given = lines(drawn + "abc" + TAB + "1", "a" + TAB + "2");
        var parts = new WailaParts(part -> part == Part.BODY ? given : Given.NOTHING, part -> List.of(), text -> {
            if (text.contains(drawn)) throw new IllegalStateException("broken");
            return width(text);
        });
        assertEquals(10, parts.columns().of("a" + TAB + "2").get(1).gap());
    }

    @Test
    void withoutMarksNothingIsMeasured() {
        var parts = new WailaParts(part -> lines("a"), part -> fail("Waila's own lines"), text -> fail("measured"));
        assertNull(parts.columns());
    }

    @Test
    void aPartThatFailsCostsItsOwnLinesOnly() {
        var parts = new WailaParts(part -> {
            if (part == Part.HEAD) throw new IllegalStateException("broken");
            return lines(part.name());
        }, part -> List.of(), WailaPartsTest::width);
        assertNull(parts.of(Part.HEAD).lines());
        assertEquals(List.of("BODY"), parts.of(Part.BODY).lines());
    }
}
