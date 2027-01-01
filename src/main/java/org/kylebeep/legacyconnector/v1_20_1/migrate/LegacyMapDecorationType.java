package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.Holder;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;

/**
 * Stands in for the enum {@code MapDecoration.Type} (1.20.1); 1.21.1 has data driven {@code MapDecorationType}s kept as holders in {@link MapDecorationTypes}.
 * Calls that take the type convert it with {@link #holder()}.
 * <p>
 * A mod that adds constants to the enum (a mixin that grows {@code $VALUES} with its own constructor call, the 1.20.1 idiom) is merged into this class like
 * into the real enum (the loader's stand-in mixin targets); the constant it creates is an <em>extension constant</em>, built with the constructor that
 * takes the 1.20.1 parameters (renders on frames, map colour, tracked count). {@link MapDecorations1201} registers a 1.21.1 type of its own for each of
 * them (while the registry is open), which {@link #holder()} answers.
 */
public enum LegacyMapDecorationType {
    PLAYER("PLAYER"), FRAME("FRAME"), RED_MARKER("RED_MARKER"), BLUE_MARKER("BLUE_MARKER"), TARGET_X("TARGET_X"), TARGET_POINT("TARGET_POINT"),
    PLAYER_OFF_MAP("PLAYER_OFF_MAP"), PLAYER_OFF_LIMITS("PLAYER_OFF_LIMITS"), MANSION("WOODLAND_MANSION"), MONUMENT("OCEAN_MONUMENT"),
    BANNER_WHITE("WHITE_BANNER"), BANNER_ORANGE("ORANGE_BANNER"), BANNER_MAGENTA("MAGENTA_BANNER"), BANNER_LIGHT_BLUE("LIGHT_BLUE_BANNER"),
    BANNER_YELLOW("YELLOW_BANNER"), BANNER_LIME("LIME_BANNER"), BANNER_PINK("PINK_BANNER"), BANNER_GRAY("GRAY_BANNER"),
    BANNER_LIGHT_GRAY("LIGHT_GRAY_BANNER"), BANNER_CYAN("CYAN_BANNER"), BANNER_PURPLE("PURPLE_BANNER"), BANNER_BLUE("BLUE_BANNER"),
    BANNER_BROWN("BROWN_BANNER"), BANNER_GREEN("GREEN_BANNER"), BANNER_RED("RED_BANNER"), BANNER_BLACK("BLACK_BANNER"), RED_X("RED_X");

    private final String field;
    /** Extension constants only (a constant a mod added): 1.20.1's constructor parameters. */
    private final boolean extension;
    private final boolean extFrame;
    private final int extColor;
    private final boolean extTrack;

    LegacyMapDecorationType(String field) {
        this.field = field;
        this.extension = false;
        this.extFrame = false;
        this.extColor = -1;
        this.extTrack = false;
    }

    /** 1.20.1's {@code Type(boolean renderedOnFrame, int mapColor, boolean trackCount)}: the constructor a mod's enum-extension mixin calls. */
    LegacyMapDecorationType(boolean renderedOnFrame, int mapColor, boolean trackCount) {
        this.field = null;
        this.extension = true;
        this.extFrame = renderedOnFrame;
        this.extColor = mapColor;
        this.extTrack = trackCount;
    }

    /** {@code Type.byIcon(byte)}: the constant of that number, the nearest one for a number outside. */
    public static LegacyMapDecorationType byIcon(byte icon) {
        return values()[net.minecraft.util.Mth.clamp(icon, 0, values().length - 1)];
    }

    /** Whether a mod added this constant to the enum. */
    public boolean isExtension() {
        return extension;
    }

    /** The extension constants (those a mod added), in ordinal order. */
    public static java.util.List<LegacyMapDecorationType> extensions() {
        java.util.List<LegacyMapDecorationType> out = new java.util.ArrayList<>();
        for (LegacyMapDecorationType t : values()) if (t.extension) out.add(t);
        return out;
    }

    /** The 1.21.1 type a registration pass makes for an extension constant (the 1.20.1 constructor parameters; the icon is the constant's own asset). */
    MapDecorationType extensionType(net.minecraft.resources.ResourceLocation assetId) {
        return new MapDecorationType(assetId, extFrame, extColor, false, extTrack);
    }

    @SuppressWarnings("unchecked")
    public Holder<MapDecorationType> holder() {
        if (extension) {
            Holder<MapDecorationType> own = MapDecorations1201.extensionHolder(this);
            if (own == null) throw new IllegalStateException("no map decoration type registered for the added constant " + name());
            return own;
        }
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
        if (extension) return extFrame;
        return holder().value().showOnItemFrame();
    }

    public boolean hasMapColor() {
        if (extension) return extColor >= 0;
        return holder().value().mapColor() >= 0;
    }

    /** The map item's tint for this decoration (1.20.1: {@code getMapColor()}, -1 without one). */
    public int getMapColor() {
        if (extension) return extColor;
        return holder().value().mapColor();
    }

    /** Whether the map counts decorations of this type (1.20.1: {@code shouldTrackCount()}; 1.21.1: {@code MapDecorationType.trackCount}). */
    public boolean shouldTrackCount() {
        if (extension) return extTrack;
        return holder().value().trackCount();
    }
}
