package legacyconnector.v1_7_10.net.minecraft.util;

public interface IIcon {
    int getIconWidth();

    int getIconHeight();

    float getMinU();

    float getMaxU();

    float getInterpolatedU(double u);

    float getMinV();

    float getMaxV();

    float getInterpolatedV(double v);

    String getIconName();

    /** 1.5.2/1.6.4 {@code Icon.getSheetWidth()}: the atlas width in pixels, from the icon's size and the part of the sheet its UVs span. */
    default int getSheetWidth() {
        float span = getMaxU() - getMinU();
        return span > 0 ? Math.round(getIconWidth() / span) : getIconWidth();
    }

    default int getSheetHeight() {
        float span = getMaxV() - getMinV();
        return span > 0 ? Math.round(getIconHeight() / span) : getIconHeight();
    }

    /** 1.5.2/1.6.4 {@code Icon.getOriginX()}: the icon's left edge on its sheet, in pixels. */
    default int getOriginX() {
        return Math.round(getMinU() * getSheetWidth());
    }

    default int getOriginY() {
        return Math.round(getMinV() * getSheetHeight());
    }

    /** The modern sprite id the shim draws this icon with ({@link #getIconName} is the name the mod registered it with). */
    default String mcc$modernName() {
        return mcc$modernName(true);
    }

    /**
     * {@link #mcc$modernName()} for a caller that draws from the block atlas or from the item atlas, which may both have an icon of the name. A mod's own icon
     * class passes on the name of the icon it wraps, with a part of its own behind it at most.
     */
    default String mcc$modernName(boolean block) {
        return legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap.mcc$spriteId(getIconName(), block);
    }
}
