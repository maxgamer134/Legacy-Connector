package org.kylebeep.legacyconnector.v1_20_1.migrate;

import org.kylebeep.legacyconnector.mixin.WidgetPlaceAccess;

/**
 * The edges x0, x1, y0 and y1 of 1.20.1's {@code AbstractSelectionList} (and before) were plain fields; today the list has a place and a size. A mod's list
 * may answer {@code getX()}, {@code setX(int)}, {@code getBottom()} or {@code setWidth(int)} from those fields (settings lists of several mods do), so they
 * are read and written in the widget's own fields here: asked through the methods, the two would call each other without end.
 */
public final class ListEdges1201 {
    private ListEdges1201() {}

    public static int left(WidgetPlaceAccess list) { return list.legacyconnector$placeX(); }

    public static int right(WidgetPlaceAccess list) { return list.legacyconnector$placeX() + list.legacyconnector$placeWidth(); }

    public static int top(WidgetPlaceAccess list) { return list.legacyconnector$placeY(); }

    public static int bottom(WidgetPlaceAccess list) { return list.legacyconnector$placeY() + list.legacyconnector$placeHeight(); }

    /** One edge written: the opposite one stays where it is. */
    public static void left(WidgetPlaceAccess list, int x0) {
        int right = right(list);
        list.legacyconnector$placeX(x0);
        list.legacyconnector$placeWidth(right - x0);
    }

    public static void right(WidgetPlaceAccess list, int x1) { list.legacyconnector$placeWidth(x1 - left(list)); }

    public static void top(WidgetPlaceAccess list, int y0) {
        int bottom = bottom(list);
        list.legacyconnector$placeY(y0);
        list.legacyconnector$placeHeight(bottom - y0);
    }

    public static void bottom(WidgetPlaceAccess list, int y1) { list.legacyconnector$placeHeight(y1 - top(list)); }

    /** {@code setLeftPos(int)}: x0, and x1 at the list's width from it. */
    public static void moveTo(WidgetPlaceAccess list, int x0, int width) {
        list.legacyconnector$placeX(x0);
        list.legacyconnector$placeWidth(width);
    }

    /** {@code updateSize(width, height, y0, y1)}: x0 0, x1 the width, y0 and y1 as given. */
    public static void all(WidgetPlaceAccess list, int width, int y0, int y1) {
        moveTo(list, 0, width);
        list.legacyconnector$placeY(y0);
        list.legacyconnector$placeHeight(y1 - y0);
    }
}
