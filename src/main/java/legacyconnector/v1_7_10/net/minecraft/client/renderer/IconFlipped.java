package legacyconnector.v1_7_10.net.minecraft.client.renderer;

import legacyconnector.v1_7_10.net.minecraft.util.IIcon;

/** An icon read mirrored horizontally and/or vertically (doors, beds, pistons use it). */
public class IconFlipped implements IIcon {
    public IIcon baseIcon;
    private final boolean flipU;
    private final boolean flipV;

    public IconFlipped(IIcon icon, boolean flipU, boolean flipV) {
        this.baseIcon = icon;
        this.flipU = flipU;
        this.flipV = flipV;
    }

    @Override
    public int getIconWidth() {
        return baseIcon.getIconWidth();
    }

    @Override
    public int getIconHeight() {
        return baseIcon.getIconHeight();
    }

    @Override
    public float getMinU() {
        return flipU ? baseIcon.getMaxU() : baseIcon.getMinU();
    }

    @Override
    public float getMaxU() {
        return flipU ? baseIcon.getMinU() : baseIcon.getMaxU();
    }

    @Override
    public float getInterpolatedU(double u) {
        float span = getMaxU() - getMinU();
        return getMinU() + span * ((float) u / 16.0F);
    }

    @Override
    public float getMinV() {
        return baseIcon.getMinV(); // flipped or not, in 1.7.10: an icon turned over in V is one row stretched
    }

    @Override
    public float getMaxV() {
        return flipV ? baseIcon.getMinV() : baseIcon.getMaxV();
    }

    @Override
    public float getInterpolatedV(double v) {
        float span = getMaxV() - getMinV();
        return getMinV() + span * ((float) v / 16.0F);
    }

    @Override
    public String getIconName() {
        return baseIcon.getIconName();
    }

    @Override
    public String mcc$modernName() {
        return baseIcon.mcc$modernName();
    }

    @Override
    public String mcc$modernName(boolean block) {
        return baseIcon.mcc$modernName(block);
    }
}
