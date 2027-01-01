package org.kylebeep.legacyconnector.v1_16_5.client;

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
    /** 1.16's {@code AbstractOption.AUTO_JUMP}. */
    public static final BooleanOption1165 AUTO_JUMP = new BooleanOption1165("options.autoJump", o -> o.autoJump().get(), (o, v) -> o.autoJump().set(v));

    /** 1.16's {@code AbstractOption.BIOME_BLEND_RADIUS}: 0 to 7, shown as the blend width (1x1 to 15x15); a change rebuilds the chunks. */
    public static final ProgressOption1165 BIOME_BLEND_RADIUS = new ProgressOption1165("options.biomeBlendRadius", 0.0, 7.0, 1.0F,
            o -> (double) o.biomeBlendRadius().get(),
            (o, v) -> {
                o.biomeBlendRadius().set(Math.max(0, Math.min(7, v.intValue())));
                net.minecraft.client.Minecraft.getInstance().levelRenderer.allChanged();
            },
            (o, option) -> option.genericValueLabel(Component.translatable("options.biomeBlendRadius." + (o.biomeBlendRadius().get() * 2 + 1))));

    /**
     * 1.16's {@code AbstractOption.AMBIENT_OCCLUSION}: a cycle over off / minimum / maximum. 1.21.1 keeps only on and off, so a step toggles it; a change
     * rebuilds the chunks.
     */
    public static final CycleOption1165 AMBIENT_OCCLUSION = new CycleOption1165("options.ao",
            (o, step) -> {
                o.ambientOcclusion().set(!o.ambientOcclusion().get());
                net.minecraft.client.Minecraft.getInstance().levelRenderer.allChanged();
            },
            (o, option) -> option.genericValueLabel(net.minecraft.network.chat.CommonComponents.optionStatus(o.ambientOcclusion().get())));

    /**
     * 1.16 to 1.18's {@code Option.FRAMERATE_LIMIT}: 10 to 260 in steps of 10, the top step shown as unlimited (mods read its range for their own
     * settings: FPS Reducer, BetterF3). 1.21.1's option applies the limit to the window itself.
     */
    public static final ProgressOption1165 FRAMERATE_LIMIT = new ProgressOption1165("options.framerateLimit", 10.0, 260.0, 10.0F,
            o -> (double) o.framerateLimit().get(),
            (o, v) -> o.framerateLimit().set(Math.max(10, Math.min(260, v.intValue()))),
            (o, option) -> {
                double value = option.get(o);
                return value == option.getMaxValue() ? option.genericValueLabel(Component.translatable("options.framerateLimit.max"))
                        : option.genericValueLabel(Component.translatable("options.framerate", (int) value));
            });

    /** 1.16 to 1.18's {@code Option.GUI_SCALE}: a cycle from auto (0) to the largest scale the window allows; 1.21.1's option resizes the display. */
    public static final CycleOption1165 GUI_SCALE = new CycleOption1165("options.guiScale",
            (o, step) -> {
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                int max = mc.getWindow().calculateScale(0, mc.isEnforceUnicode()) + 1;
                o.guiScale().set(Math.floorMod(o.guiScale().get() + step, max));
            },
            (o, option) -> o.guiScale().get() == 0 ? option.genericValueLabel(Component.translatable("options.guiScale.auto"))
                    : option.genericValueLabel(o.guiScale().get()));

    /**
     * 1.16's {@code AbstractOption.NARRATOR}: a cycle over off / all / chat / system (a mod's key or button steps it). The label reads "not available"
     * where the system has no narrator; 1.21.1's option tells the narrator of the change itself.
     */
    public static final CycleOption1165 NARRATOR = new CycleOption1165("options.narrator",
            (o, step) -> o.narrator().set(net.minecraft.client.NarratorStatus.byId(
                    Math.floorMod(o.narrator().get().getId() + step, net.minecraft.client.NarratorStatus.values().length))),
            (o, option) -> net.minecraft.client.Minecraft.getInstance().getNarrator().isActive()
                    ? option.genericValueLabel(o.narrator().get().getName())
                    : option.genericValueLabel(Component.translatable("options.narrator.notavailable")));

    /** 1.14 to 1.18's {@code Option.ATTACK_INDICATOR}: a cycle over off / crosshair / hotbar. */
    public static final CycleOption1165 ATTACK_INDICATOR = new CycleOption1165("options.attackIndicator",
            (o, step) -> o.attackIndicator().set(net.minecraft.client.AttackIndicatorStatus.byId(o.attackIndicator().get().getId() + step)),
            (o, option) -> option.genericValueLabel(Component.translatable(o.attackIndicator().get().getKey())));

    /** 1.16's {@code AbstractOption.USE_FULLSCREEN}: on/off over the window's fullscreen state. */
    public static final BooleanOption1165 USE_FULLSCREEN = new BooleanOption1165("options.fullscreen", o -> o.fullscreen().get(), (o, v) -> o.fullscreen().set(v));

    /** 1.16's {@code AbstractOption.ENABLE_VSYNC}; 1.21.1's option tells the window itself. */
    public static final BooleanOption1165 ENABLE_VSYNC = new BooleanOption1165("options.vsync", o -> o.enableVsync().get(), (o, v) -> o.enableVsync().set(v));

    /** 1.16's {@code AbstractOption.VIEW_BOBBING}. */
    public static final BooleanOption1165 VIEW_BOBBING = new BooleanOption1165("options.viewBobbing", o -> o.bobView().get(), (o, v) -> o.bobView().set(v));

    /** The widgets the list's rows were built with ({@code OptionsRowList.findOption}), per list and option. */
    private static final java.util.Map<net.minecraft.client.gui.components.OptionsList, java.util.Map<Option1165, AbstractWidget>> BUILT =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static AbstractWidget build(net.minecraft.client.gui.components.OptionsList list, Option1165 option, int width) {
        AbstractWidget w = option.createButton(net.minecraft.client.Minecraft.getInstance().options, 0, 0, width);
        BUILT.computeIfAbsent(list, k -> new java.util.IdentityHashMap<>()).put(option, w);
        return w;
    }

    /** {@code optionsRowList.findOption(option)}: the widget made for the option, or null. */
    public static AbstractWidget findOption(net.minecraft.client.gui.components.OptionsList list, Option1165 option) {
        java.util.Map<Option1165, AbstractWidget> m = BUILT.get(list);
        return m == null ? null : m.get(option);
    }

    private final Component caption;
    private Optional<List<FormattedCharSequence>> toolTip = Optional.empty();

    public Option1165(String key) {
        this.caption = Component.translatable(key);
    }

    public abstract AbstractWidget createButton(Options options, int x, int y, int width);

    /** The text of the option with its value; each kind of option writes its own, one that does not shows its name. */
    public Component getMessage(Options options) {
        return getCaption();
    }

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
        list.addSmall(build(list, option, 310), null);
        return list.children().size() - 1;
    }

    /** {@code optionsRowList.addSmall(left, right)}: two half-width widgets on one row ({@code right} may be null). */
    public static void addSmall(net.minecraft.client.gui.components.OptionsList list, Option1165 left, Option1165 right) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        list.addSmall(build(list, left, 150), right == null ? null : build(list, right, 150));
    }

    /** {@code optionsRowList.addSmall(options)}: two per row. */
    public static void addSmall(net.minecraft.client.gui.components.OptionsList list, Option1165[] options) {
        for (int i = 0; i < options.length; i += 2) addSmall(list, options[i], i + 1 < options.length ? options[i + 1] : null);
    }
}
