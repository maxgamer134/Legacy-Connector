package org.kylepitcock.legacyconnector.v1_16_5.client;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;

/**
 * Minecraft 1.16's {@code AbstractOption} (Mojang: {@code Option}): a setting a screen shows as a widget. 1.19 replaced the family by
 * {@code OptionInstance}; forward stage A1 renames the class here, and {@link ProgressOption1165}, {@link BooleanOption1165} and
 * {@link CycleOption1165} stand in for the kinds mods build for their own settings screens. The widgets are 1.21.1 widgets.
 */
public abstract class Option1165 {
    private final Component caption;
    private Optional<List<FormattedCharSequence>> toolTip = Optional.empty();

    public Option1165(String key) {
        this.caption = Component.translatable(key);
    }

    public abstract AbstractWidget createButton(Options options, int x, int y, int width);

    public Component getCaption() {
        return caption;
    }

    public void setTooltip(List<FormattedCharSequence> tooltip) {
        this.toolTip = Optional.of(tooltip);
    }

    public Optional<List<FormattedCharSequence>> getTooltip() {
        return toolTip;
    }

    protected Component pixelValueLabel(int value) {
        return Component.translatable("options.pixel_value", getCaption(), value);
    }

    protected Component percentValueLabel(double value) {
        return Component.translatable("options.percent_value", getCaption(), (int) (value * 100.0));
    }

    protected Component percentAddValueLabel(int value) {
        return Component.translatable("options.percent_add_value", getCaption(), value);
    }

    protected Component genericValueLabel(Component value) {
        return Component.translatable("options.generic_value", getCaption(), value);
    }

    protected Component genericValueLabel(int value) {
        return genericValueLabel(Component.literal(Integer.toString(value)));
    }

    protected MutableComponent captionCopy() {
        return getCaption().copy();
    }

    /** {@code optionsRowList.addBig(option)}: the option's widget, full width, on a row of its own; answers the row's index as 1.16 did. */
    public static int addBig(net.minecraft.client.gui.components.OptionsList list, Option1165 option) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        list.addSmall(option.createButton(mc.options, 0, 0, 310), null);
        return list.children().size() - 1;
    }

    /** {@code optionsRowList.addSmall(left, right)}: two half-width widgets on one row ({@code right} may be null). */
    public static void addSmall(net.minecraft.client.gui.components.OptionsList list, Option1165 left, Option1165 right) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        list.addSmall(left.createButton(mc.options, 0, 0, 150), right == null ? null : right.createButton(mc.options, 0, 0, 150));
    }

    /** {@code optionsRowList.addSmall(options)}: two per row. */
    public static void addSmall(net.minecraft.client.gui.components.OptionsList list, Option1165[] options) {
        for (int i = 0; i < options.length; i += 2) addSmall(list, options[i], i + 1 < options.length ? options[i + 1] : null);
    }
}
