package org.kylepitcock.legacyconnector.v1_16_5.client;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Minecraft 1.16's {@code IteratableOption} (Mojang: {@code CycleOption}): a button that steps through values (see {@link Option1165}). */
public class CycleOption1165 extends Option1165 {
    private final BiConsumer<Options, Integer> setter;
    private final BiFunction<Options, CycleOption1165, Component> toString;

    public CycleOption1165(String key, BiConsumer<Options, Integer> setter, BiFunction<Options, CycleOption1165, Component> toString) {
        super(key);
        this.setter = setter;
        this.toString = toString;
    }

    public void toggle(Options options, int step) {
        setter.accept(options, step);
        options.save();
    }

    public Component getMessage(Options options) {
        return toString.apply(options, this);
    }

    @Override
    public AbstractWidget createButton(Options options, int x, int y, int width) {
        return Button.builder(getMessage(options), button -> {
            toggle(options, 1);
            button.setMessage(getMessage(options));
        }).bounds(x, y, width, 20).build();
    }
}
