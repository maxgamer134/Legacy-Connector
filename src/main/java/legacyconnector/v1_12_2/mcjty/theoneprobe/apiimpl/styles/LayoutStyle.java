package legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.styles;

import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ElementAlignment;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ILayoutStyle;

public class LayoutStyle implements ILayoutStyle {
    private Integer borderColor = null;
    private int spacing = -1;
    private ElementAlignment alignment = ElementAlignment.ALIGN_TOPLEFT;

    @Override
    public LayoutStyle borderColor(Integer c) {
        this.borderColor = c;
        return this;
    }

    @Override
    public LayoutStyle spacing(int f) {
        this.spacing = f;
        return this;
    }

    @Override
    public ILayoutStyle alignment(ElementAlignment alignment) {
        this.alignment = alignment;
        return this;
    }

    @Override
    public Integer getBorderColor() {
        return borderColor;
    }

    @Override
    public int getSpacing() {
        return spacing;
    }

    @Override
    public ElementAlignment getAlignment() {
        return alignment;
    }
}
