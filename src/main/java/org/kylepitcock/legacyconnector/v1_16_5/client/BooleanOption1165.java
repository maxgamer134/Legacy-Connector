package org.kylepitcock.legacyconnector.v1_16_5.client;

import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Minecraft 1.16's {@code BooleanOption}: an on/off button (see {@link Option1165}). */
public class BooleanOption1165 extends Option1165 {
    private final Predicate<Options> getter;
    private final BiConsumer<Options, Boolean> setter;
    private final Component tooltip;

    public BooleanOption1165(String key, Predicate<Options> getter, BiConsumer<Options, Boolean> setter) {
        this(key, null, getter, setter);
    }

    public BooleanOption1165(String key, Component tooltip, Predicate<Options> getter, BiConsumer<Options, Boolean> setter) {
        super(key);
        this.getter = getter;
        this.setter = setter;
        this.tooltip = tooltip;
    }

    public void set(Options options, String value) {
        set(options, "true".equals(value));
    }

    public void toggle(Options options) {
        set(options, !get(options));
    }

    private void set(Options options, boolean value) {
        setter.accept(options, value);
    }

    public boolean get(Options options) {
        return getter.test(options);
    }

    public Component getMessage(Options options) {
        return CommonComponents.optionStatus(getCaption(), get(options));
    }

    @Override
    public AbstractWidget createButton(Options options, int x, int y, int width) {
        Button.Builder b = Button.builder(getMessage(options), button -> {
            toggle(options);
            button.setMessage(getMessage(options));
        }).bounds(x, y, width, 20);
        if (tooltip != null) b.tooltip(Tooltip.create(tooltip));
        return b.build();
    }
}
