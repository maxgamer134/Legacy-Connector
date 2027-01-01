package legacyconnector.v1_20_1.net.minecraftforge.client.gui.widget;

import java.text.DecimalFormat;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** Forge 1.20.1's slider with a real value range, step and precision (the vanilla slider only knows 0 to 1). */
public class ForgeSlider extends AbstractSliderButton {
    protected final Component prefix;
    protected final Component suffix;
    protected final double minValue;
    protected final double maxValue;
    protected final double stepSize;
    protected final int precision;
    protected final boolean drawString;
    private final DecimalFormat format;

    public ForgeSlider(int x, int y, int width, int height, Component prefix, Component suffix, double minValue, double maxValue, double currentValue,
            double stepSize, int precision, boolean drawString) {
        super(x, y, width, height, CommonComponents.EMPTY, 0.0);
        this.prefix = prefix;
        this.suffix = suffix;
        this.minValue = minValue;
        this.maxValue = maxValue;
        this.stepSize = Math.abs(stepSize);
        this.value = snapToNearest((currentValue - minValue) / (maxValue - minValue));
        this.precision = precision;
        this.drawString = drawString;
        this.format = new DecimalFormat(pattern(this.stepSize, precision));
        updateMessage();
    }

    public ForgeSlider(int x, int y, int width, int height, Component prefix, Component suffix, double minValue, double maxValue, double currentValue,
            boolean drawString) {
        this(x, y, width, height, prefix, suffix, minValue, maxValue, currentValue, 1, 0, drawString);
    }

    public double getValue() {
        return value * (maxValue - minValue) + minValue;
    }

    public int getValueInt() {
        return (int) Math.round(getValue());
    }

    public long getValueLong() {
        return Math.round(getValue());
    }

    public void setValue(double newValue) {
        this.value = snapToNearest((newValue - minValue) / (maxValue - minValue));
        updateMessage();
    }

    private double snapToNearest(double newValue) {
        if (stepSize <= 0.0) return Mth.clamp(newValue, 0.0, 1.0);
        newValue = Mth.lerp(Mth.clamp(newValue, 0.0, 1.0), minValue, maxValue);
        newValue = stepSize * Math.round(newValue / stepSize);
        if (minValue > maxValue) newValue = Mth.clamp(newValue, maxValue, minValue);
        else newValue = Mth.clamp(newValue, minValue, maxValue);
        return Mth.map(newValue, minValue, maxValue, 0.0, 1.0);
    }

    protected void applyValue() {
    }

    protected void updateMessage() {
        if (drawString) setMessage(Component.literal("").append(prefix).append(getValueString()).append(suffix));
        else setMessage(Component.empty());
    }

    public String getValueString() {
        return format.format(getValue());
    }

    /** Forge's number pattern: the step's own decimals; {@code precision} counts only for a slider without steps. */
    private static String pattern(double stepSize, int precision) {
        if (stepSize == 0.0) {
            int decimals = Math.min(precision, 4);
            return decimals > 0 ? "0." + "0".repeat(decimals) : "0";
        }
        return Mth.equal(stepSize, Math.floor(stepSize)) ? "0" : Double.toString(stepSize).replaceAll("\\d", "0");
    }

    // 1.20.1's slider put every change through the steps; 1.21.1's sets the place the mouse or a key asks for
    @Override
    public void onClick(double mouseX, double mouseY) {
        setValueFromMouse(mouseX);
    }

    @Override
    protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
        super.onDrag(mouseX, mouseY, dragX, dragY);
        setValueFromMouse(mouseX);
    }

    /** One step left or right; as in Forge, the key is not used up. */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean left = keyCode == GLFW.GLFW_KEY_LEFT;
        if (left || keyCode == GLFW.GLFW_KEY_RIGHT) {
            if (minValue > maxValue) left = !left;
            float direction = left ? -1.0F : 1.0F;
            if (stepSize <= 0.0) setSliderValue(value + direction / (width - 8));
            else setValue(getValue() + direction * stepSize);
        }
        return false;
    }

    private void setValueFromMouse(double mouseX) {
        setSliderValue((mouseX - (getX() + 4)) / (width - 8));
    }

    private void setSliderValue(double sliderValue) {
        double old = value;
        value = snapToNearest(sliderValue);
        if (!Mth.equal(old, value)) applyValue();
        updateMessage();
    }

    /**
     * 1.20.1's {@code AbstractWidget.renderTexture} (gone in 1.21.1), inherited by the slider: mod sliders override it and call it with {@code super}.
     */
    public void renderTexture(net.minecraft.client.gui.GuiGraphics graphics, net.minecraft.resources.ResourceLocation texture, int x, int y, int u, int v,
            int diff, int width, int height, int textureWidth, int textureHeight) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.Round7ClientCompat.widgetRenderTexture(this, graphics, texture, x, y, u, v, diff, width, height,
                textureWidth, textureHeight);
    }
}
