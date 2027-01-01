package org.kylebeep.legacyconnector.compat.mekanism;

/** Mekanism 10.4's {@code ModuleColorData} (1.20.1). */
public final class ModuleColorData extends ModuleIntegerData {
    private final boolean handlesAlpha;

    public static ModuleColorData argb() {
        return argb(0xFFFFFFFF);
    }

    public static ModuleColorData argb(int defaultColor) {
        return new ModuleColorData(defaultColor, true);
    }

    public static ModuleColorData rgb() {
        return rgb(0xFFFFFFFF);
    }

    public static ModuleColorData rgb(int defaultColor) {
        return new ModuleColorData(defaultColor, false);
    }

    private ModuleColorData(int def, boolean handlesAlpha) {
        super(handlesAlpha ? def : def | 0xFF000000);
        this.handlesAlpha = handlesAlpha;
    }

    @Override
    protected int sanitizeValue(int value) {
        return handlesAlpha ? value : value | 0xFF000000;
    }

    public boolean handlesAlpha() {
        return handlesAlpha;
    }
}
