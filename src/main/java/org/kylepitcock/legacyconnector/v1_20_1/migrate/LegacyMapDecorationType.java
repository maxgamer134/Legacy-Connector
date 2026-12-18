package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.Holder;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;

/**
 * Stands in for the enum {@code MapDecoration.Type} (1.20.1); 1.21.1 has data driven {@code MapDecorationType}s kept as holders in {@link MapDecorationTypes}.
 * Calls that take the type convert it with {@link #holder()}.
 */
public enum LegacyMapDecorationType {
    PLAYER("PLAYER"), FRAME("FRAME"), RED_MARKER("RED_MARKER"), BLUE_MARKER("BLUE_MARKER"), TARGET_X("TARGET_X"), TARGET_POINT("TARGET_POINT"),
    PLAYER_OFF_MAP("PLAYER_OFF_MAP"), PLAYER_OFF_LIMITS("PLAYER_OFF_LIMITS"), MANSION("WOODLAND_MANSION"), MONUMENT("OCEAN_MONUMENT"),
    BANNER_WHITE("WHITE_BANNER"), BANNER_ORANGE("ORANGE_BANNER"), BANNER_MAGENTA("MAGENTA_BANNER"), BANNER_LIGHT_BLUE("LIGHT_BLUE_BANNER"),
    BANNER_YELLOW("YELLOW_BANNER"), BANNER_LIME("LIME_BANNER"), BANNER_PINK("PINK_BANNER"), BANNER_GRAY("GRAY_BANNER"),
    BANNER_LIGHT_GRAY("LIGHT_GRAY_BANNER"), BANNER_CYAN("CYAN_BANNER"), BANNER_PURPLE("PURPLE_BANNER"), BANNER_BLUE("BLUE_BANNER"),
    BANNER_BROWN("BROWN_BANNER"), BANNER_GREEN("GREEN_BANNER"), BANNER_RED("RED_BANNER"), BANNER_BLACK("BLACK_BANNER"), RED_X("RED_X");

    private final String field;

    LegacyMapDecorationType(String field) {
        this.field = field;
    }

    @SuppressWarnings("unchecked")
    public Holder<MapDecorationType> holder() {
        try {
            return (Holder<MapDecorationType>) MapDecorationTypes.class.getField(field).get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("no map decoration type " + field, e);
        }
    }

    public static Holder<MapDecorationType> holder(LegacyMapDecorationType type) {
        return type.holder();
    }

    /** The constant for a decoration holder (null for null; a data pack type without a legacy constant answers {@link #RED_X}). */
    public static LegacyMapDecorationType of(Holder<MapDecorationType> holder) {
        if (holder == null) return null;
        LegacyMapDecorationType registered = MapDecorations1201.legacyType(holder);
        if (registered != null) return registered;
        for (LegacyMapDecorationType t : values()) {
            try {
                Holder<MapDecorationType> own = t.holder();
                if (own == holder || own.is(holder)) return t;
            } catch (IllegalStateException ignored) {
                // a constant without a 1.21.1 field: skip it
            }
        }
        return RED_X;
    }

    public byte getIcon() {
        return (byte) ordinal();
    }

    public boolean isRenderedOnFrame() {
        return holder().value().showOnItemFrame();
    }

    public boolean hasMapColor() {
        return holder().value().mapColor() >= 0;
    }

    /** The map item's tint for this decoration (1.20.1: {@code getMapColor()}, -1 without one). */
    public int getMapColor() {
        return holder().value().mapColor();
    }

    /** Whether the map counts decorations of this type (1.20.1: {@code shouldTrackCount()}; 1.21.1: {@code MapDecorationType.trackCount}). */
    public boolean shouldTrackCount() {
        return holder().value().trackCount();
    }
}
