package legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.styles;

import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProgressStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.NumberFormat;

public class ProgressStyle implements IProgressStyle {
    private int borderColor = 0xffffffff;
    private int filledColor = 0xffaaaaaa;
    private int alternatefilledColor = 0xffaaaaaa;
    private int backgroundColor = 0xff000000;
    private boolean showText = true;
    private NumberFormat numberFormat = NumberFormat.FULL;
    private String prefix = "";
    private String suffix = "";
    private int width = 100;
    private int height = 12;
    private boolean lifeBar = false;
    private boolean armorBar = false;

    @Override
    public ProgressStyle borderColor(int c) {
        this.borderColor = c;
        return this;
    }

    @Override
    public ProgressStyle backgroundColor(int c) {
        this.backgroundColor = c;
        return this;
    }

    @Override
    public ProgressStyle filledColor(int c) {
        this.filledColor = c;
        return this;
    }

    @Override
    public ProgressStyle alternateFilledColor(int c) {
        this.alternatefilledColor = c;
        return this;
    }

    @Override
    public ProgressStyle showText(boolean s) {
        this.showText = s;
        return this;
    }

    @Override
    public ProgressStyle numberFormat(NumberFormat f) {
        this.numberFormat = f;
        return this;
    }

    @Override
    public ProgressStyle prefix(String prefix) {
        this.prefix = prefix;
        return this;
    }

    @Override
    public ProgressStyle suffix(String suffix) {
        this.suffix = suffix;
        return this;
    }

    @Override
    public ProgressStyle width(int w) {
        this.width = w;
        return this;
    }

    @Override
    public ProgressStyle height(int h) {
        this.height = h;
        return this;
    }

    @Override
    public ProgressStyle lifeBar(boolean l) {
        this.lifeBar = l;
        return this;
    }

    @Override
    public ProgressStyle armorBar(boolean l) {
        this.armorBar = l;
        return this;
    }

    @Override
    public int getBorderColor() {
        return borderColor;
    }

    @Override
    public int getBackgroundColor() {
        return backgroundColor;
    }

    @Override
    public int getFilledColor() {
        return filledColor;
    }

    @Override
    public int getAlternatefilledColor() {
        return alternatefilledColor;
    }

    @Override
    public boolean isShowText() {
        return showText;
    }

    @Override
    public NumberFormat getNumberFormat() {
        return numberFormat;
    }

    @Override
    public String getPrefix() {
        return prefix;
    }

    @Override
    public String getSuffix() {
        return suffix;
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
    public boolean isLifeBar() {
        return lifeBar;
    }

    @Override
    public boolean isArmorBar() {
        return armorBar;
    }
}
