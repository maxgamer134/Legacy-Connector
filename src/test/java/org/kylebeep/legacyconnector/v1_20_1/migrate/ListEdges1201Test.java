package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.mixin.WidgetPlaceAccess;

/** The old list's four edges on today's place and size; what each method did is read in 1.20.1's {@code AbstractSelectionList}. */
class ListEdges1201Test {
    @Test
    void anEdgeIsWrittenAloneAsAField() {
        Place list = new Place(10, 32, 200, 148);
        assertEquals("10 210 32 180", edges(list));
        ListEdges1201.left(list, 40);
        assertEquals("40 210 32 180", edges(list));
        ListEdges1201.right(list, 300);
        assertEquals("40 300 32 180", edges(list));
        ListEdges1201.top(list, 50);
        assertEquals("40 300 50 180", edges(list));
        ListEdges1201.bottom(list, 90);
        assertEquals("40 300 50 90", edges(list));
    }

    /** A settings list's own setX(int): x0 = x, x1 = x + width. Beyond the old right edge the width is below zero between the two. */
    @Test
    void aListMovesByItsTwoEdges() {
        Place list = new Place(0, 32, 100, 148);
        ListEdges1201.left(list, 250);
        ListEdges1201.right(list, 350);
        assertEquals("250 350 32 180", edges(list));
    }

    @Test
    void setLeftPosTakesTheRightEdgeAlongAndUpdateSizeStartsAtTheLeft() {
        Place list = new Place(10, 32, 200, 148);
        ListEdges1201.moveTo(list, 60, 200);
        assertEquals("60 260 32 180", edges(list));
        ListEdges1201.all(list, 320, 24, 200);
        assertEquals("0 320 24 200", edges(list));
    }

    private static String edges(WidgetPlaceAccess list) {
        return ListEdges1201.left(list) + " " + ListEdges1201.right(list) + " " + ListEdges1201.top(list) + " " + ListEdges1201.bottom(list);
    }

    private static final class Place implements WidgetPlaceAccess {
        private int x, y, width, height;

        Place(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        @Override public int legacyconnector$placeX() { return x; }

        @Override public void legacyconnector$placeX(int x) { this.x = x; }

        @Override public int legacyconnector$placeY() { return y; }

        @Override public void legacyconnector$placeY(int y) { this.y = y; }

        @Override public int legacyconnector$placeWidth() { return width; }

        @Override public void legacyconnector$placeWidth(int width) { this.width = width; }

        @Override public int legacyconnector$placeHeight() { return height; }

        @Override public void legacyconnector$placeHeight(int height) { this.height = height; }
    }
}
