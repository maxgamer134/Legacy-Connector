package org.kylepitcock.legacyconnector.v1_16_5.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.gui.widget.ExtendedButton;

/**
 * Forge 36 to 40's GUI {@code Slider} (Forge 41 replaced it with {@code ForgeSlider}): a button whose public {@link #sliderValue} (0 to 1) maps onto
 * {@link #minValue} to {@link #maxValue}, showing {@code prefix + value + suffix} and telling its {@link ISlider} on each change. Mods extend it, so its
 * fields and hooks keep their Forge names. It is drawn with the vanilla slider sprites; {@link #renderBg} draws the handle, as Forge's did.
 */
public class Slider1165 extends ExtendedButton {
    private static final ResourceLocation SLIDER = ResourceLocation.withDefaultNamespace("widget/slider");
    private static final ResourceLocation SLIDER_HIGHLIGHTED = ResourceLocation.withDefaultNamespace("widget/slider_highlighted");
    private static final ResourceLocation HANDLE = ResourceLocation.withDefaultNamespace("widget/slider_handle");
    private static final ResourceLocation HANDLE_HIGHLIGHTED = ResourceLocation.withDefaultNamespace("widget/slider_handle_highlighted");

    /** The value of this slider control, 0 to 1. */
    public double sliderValue = 1.0;
    public Component dispString;
    /** Whether the slider is being dragged. */
    public boolean dragging = false;
    public boolean showDecimal = true;
    public double minValue = 0.0;
    public double maxValue = 5.0;
    public int precision = 1;
    public ISlider parent = null;
    public Component suffix;
    public boolean drawString = true;

    private GuiGraphics graphics;

    public Slider1165(int x, int y, int width, int height, Component prefix, Component suf, double minVal, double maxVal, double currentVal, boolean showDec,
            boolean drawStr, OnPress handler) {
        this(x, y, width, height, prefix, suf, minVal, maxVal, currentVal, showDec, drawStr, handler, null);
    }

    public Slider1165(int x, int y, int width, int height, Component prefix, Component suf, double minVal, double maxVal, double currentVal, boolean showDec,
            boolean drawStr, OnPress handler, ISlider par) {
        super(x, y, width, height, prefix, handler);
        minValue = minVal;
        maxValue = maxVal;
        sliderValue = (currentVal - minValue) / (maxValue - minValue);
        dispString = prefix;
        parent = par;
        suffix = suf;
        showDecimal = showDec;
        String val;
        if (showDecimal) {
            val = Double.toString(getValue());
            precision = Math.min(val.substring(val.indexOf('.') + 1).length(), 4);
        } else {
            val = Integer.toString(getValueInt());
            precision = 0;
        }
        setMessage(Component.empty().append(dispString).append(val).append(suffix));
        drawString = drawStr;
        if (!drawString) setMessage(Component.empty());
    }

    public Slider1165(int x, int y, Component displayStr, double minVal, double maxVal, double currentVal, OnPress handler, ISlider par) {
        this(x, y, 150, 20, displayStr, Component.empty(), minVal, maxVal, currentVal, true, true, handler, par);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.setColor(1.0F, 1.0F, 1.0F, alpha);
        graphics.blitSprite(isHoveredOrFocused() ? SLIDER_HIGHLIGHTED : SLIDER, getX(), getY(), getWidth(), getHeight());
        this.graphics = graphics;
        try {
            renderBg(graphics.pose(), Minecraft.getInstance(), mouseX, mouseY);
        } finally {
            this.graphics = null;
        }
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        int color = getFGColor() | Mth.ceil(alpha * 255.0F) << 24;
        graphics.drawCenteredString(Minecraft.getInstance().font, getMessage(), getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, color);
    }

    /** Forge's {@code renderBg}: moves the value while dragging and draws the handle (a subclass may draw its own). */
    protected void renderBg(PoseStack pose, Minecraft minecraft, int mouseX, int mouseY) {
        if (!visible) return;
        if (dragging) {
            sliderValue = (mouseX - (getX() + 4)) / (double) (getWidth() - 8);
            updateSlider();
        }
        GuiGraphics g = graphics;
        if (g != null) {
            g.blitSprite(isHoveredOrFocused() ? HANDLE_HIGHLIGHTED : HANDLE, getX() + (int) (sliderValue * (getWidth() - 8)), getY(), 8, getHeight());
        }
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        sliderValue = (mouseX - (getX() + 4)) / (getWidth() - 8);
        updateSlider();
        dragging = true;
    }

    @Override
    protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
        sliderValue = (mouseX - (getX() + 4)) / (getWidth() - 8);
        updateSlider();
    }

    public void updateSlider() {
        if (sliderValue < 0.0) sliderValue = 0.0;
        if (sliderValue > 1.0) sliderValue = 1.0;
        String val;
        if (showDecimal) {
            val = Double.toString(getValue());
            if (val.substring(val.indexOf('.') + 1).length() > precision) {
                val = val.substring(0, val.indexOf('.') + precision + 1);
                if (val.endsWith(".")) val = val.substring(0, val.indexOf('.') + precision);
            } else {
                StringBuilder padded = new StringBuilder(val);
                while (padded.substring(padded.indexOf(".") + 1).length() < precision) padded.append('0');
                val = padded.toString();
            }
        } else {
            val = Integer.toString(getValueInt());
        }
        if (drawString) setMessage(Component.empty().append(dispString).append(val).append(suffix));
        if (parent != null) parent.onChangeSliderValue(this);
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        dragging = false;
    }

    public int getValueInt() {
        return (int) Math.round(getValue());
    }

    public double getValue() {
        return sliderValue * (maxValue - minValue) + minValue;
    }

    public void setValue(double d) {
        sliderValue = (d - minValue) / (maxValue - minValue);
    }

    /** Forge's slider listener: told after every change of the value. */
    public interface ISlider {
        void onChangeSliderValue(Slider1165 slider);
    }
}
