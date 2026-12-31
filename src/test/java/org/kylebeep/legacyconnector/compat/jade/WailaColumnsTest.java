package org.kylebeep.legacyconnector.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.SpecialChars;
import org.junit.jupiter.api.Test;

/** Waila's columns, with letters one pixel wide. */
class WailaColumnsTest {
    private static int width(String text) {
        return SpecialChars.patternWaila.matcher(text).replaceAll("").length();
    }

    private static WailaColumns.Piece piece(int gap, String text) {
        return new WailaColumns.Piece(gap, text);
    }

    @Test
    void linesWithoutMarksAreNotMeasured() {
        assertNull(WailaColumns.of(List.of("a", "b"), text -> {
            throw new AssertionError("measured");
        }));
    }

    @Test
    void theSecondColumnStartsAtOnePlace() {
        String first = "ab" + SpecialChars.TAB + "x", second = "abcde" + SpecialChars.TAB + "yy";
        var columns = WailaColumns.of(List.of(first, second, "a line of its own"), WailaColumnsTest::width);
        assertEquals(List.of(piece(0, "ab"), piece(11, "x")), columns.of(first));
        assertEquals(List.of(piece(0, "abcde"), piece(8, "yy")), columns.of(second));
        assertEquals(List.of(piece(0, "a line of its own")), columns.of("a line of its own"));
    }

    @Test
    void textIsMovedToTheEndOrTheMiddleOfItsColumn() {
        String right = SpecialChars.ALIGNRIGHT + "ab", middle = SpecialChars.ALIGNCENTER + "ab", both = "x" + SpecialChars.ALIGNRIGHT + "ab";
        var columns = WailaColumns.of(List.of("0123456789", right, middle, both), WailaColumnsTest::width);
        assertEquals(List.of(piece(8, "ab")), columns.of(right));
        assertEquals(List.of(piece(4, "ab")), columns.of(middle));
        assertEquals(List.of(piece(0, "x"), piece(8, "ab")), columns.of(both), "Waila measured from the text before it");
        String cell = "abcd" + SpecialChars.TAB + SpecialChars.ALIGNRIGHT + "7";
        columns = WailaColumns.of(List.of(cell, "a" + SpecialChars.TAB + "1000"), WailaColumnsTest::width);
        assertEquals(List.of(piece(0, "abcd"), piece(11, "7")), columns.of(cell));
    }
}
