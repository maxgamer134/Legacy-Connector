package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.util.IIcon;

/** A mod's own icon over a registered one: a part of its picture, named after it (connected textures), or all of it. */
public record WrappedIcon1710(IIcon whole, String part) implements IIcon {
    @Override
    public int getIconWidth() {
        return whole.getIconWidth();
    }

    @Override
    public int getIconHeight() {
        return whole.getIconHeight();
    }

    @Override
    public float getMinU() {
        return 0;
    }

    @Override
    public float getMaxU() {
        return 1;
    }

    @Override
    public float getInterpolatedU(double u) {
        return (float) u / 16;
    }

    @Override
    public float getMinV() {
        return 0;
    }

    @Override
    public float getMaxV() {
        return 1;
    }

    @Override
    public float getInterpolatedV(double v) {
        return (float) v / 16;
    }

    @Override
    public String getIconName() {
        return whole.getIconName() + part;
    }
}
