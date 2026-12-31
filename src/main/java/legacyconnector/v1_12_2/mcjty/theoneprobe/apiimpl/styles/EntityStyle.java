package legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.styles;

import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IEntityStyle;

public class EntityStyle implements IEntityStyle {
    private int width = 30;
    private int height = 40;
    private float scale = 1.0f;

    @Override
    public IEntityStyle width(int w) {
        this.width = w;
        return this;
    }

    @Override
    public IEntityStyle height(int h) {
        this.height = h;
        return this;
    }

    @Override
    public IEntityStyle scale(float s) {
        this.scale = s;
        return this;
    }

    @Override
    public int getWidth() {
        return width;
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public float getScale() {
        return scale;
    }
}
