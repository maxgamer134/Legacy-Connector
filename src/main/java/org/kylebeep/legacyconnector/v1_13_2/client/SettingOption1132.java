package org.kylebeep.legacyconnector.v1_13_2.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Gui1152;
import org.kylebeep.legacyconnector.v1_16_5.client.Option1165;
import org.kylebeep.legacyconnector.v1_16_5.client.ProgressOption1165;
import org.kylebeep.legacyconnector.v1_16_5.client.gui.OptionButton1165;

/**
 * 1.13.2's {@code GameSettings.Options}: the settings by constant, read and written through {@code GameSettings} (1.14 made each an {@code AbstractOption}).
 * Not an enum here, so an option button of the later versions can hold one; the enum's own methods are there. Each stands for today's option of the
 * settings; one the game dropped keeps its text and does nothing. Members have the 1.13.2 ids. Client only.
 */
public final class SettingOption1132 extends Option1165 {
    private static final List<SettingOption1132> ALL = new ArrayList<>();

    public static final SettingOption1132 INVERT_MOUSE = onOff("INVERT_MOUSE", "options.invertMouse", Options::invertMouseY);
    public static final SettingOption1132 SENSITIVITY = slider("SENSITIVITY", "options.sensitivity", 0, 1, 0, Options::sensitivity);
    public static final SettingOption1132 FOV = slider("FOV", "options.fov", 30, 110, 1, Options::fov);
    public static final SettingOption1132 GAMMA = slider("GAMMA", "options.gamma", 0, 1, 0, Options::gamma);
    public static final SettingOption1132 SATURATION = slider("SATURATION", "options.saturation", 0, 1, 0, null);
    public static final SettingOption1132 RENDER_DISTANCE = slider("RENDER_DISTANCE", "options.renderDistance", 2, 16, 1, Options::renderDistance);
    public static final SettingOption1132 VIEW_BOBBING = onOff("VIEW_BOBBING", "options.viewBobbing", Options::bobView);
    public static final SettingOption1132 FRAMERATE_LIMIT = slider("FRAMERATE_LIMIT", "options.framerateLimit", 10, 260, 10, Options::framerateLimit);
    public static final SettingOption1132 FBO_ENABLE = onOff("FBO_ENABLE", "options.fboEnable", null);
    public static final SettingOption1132 RENDER_CLOUDS = cycle("RENDER_CLOUDS", "options.renderClouds", Options::cloudStatus);
    public static final SettingOption1132 GRAPHICS = cycle("GRAPHICS", "options.graphics", Options::graphicsMode);
    public static final SettingOption1132 AMBIENT_OCCLUSION = cycle("AMBIENT_OCCLUSION", "options.ao", Options::ambientOcclusion);
    public static final SettingOption1132 GUI_SCALE = cycle("GUI_SCALE", "options.guiScale", Options::guiScale);
    public static final SettingOption1132 PARTICLES = cycle("PARTICLES", "options.particles", Options::particles);
    public static final SettingOption1132 CHAT_VISIBILITY = cycle("CHAT_VISIBILITY", "options.chat.visibility", Options::chatVisibility);
    public static final SettingOption1132 CHAT_COLOR = onOff("CHAT_COLOR", "options.chat.color", Options::chatColors);
    public static final SettingOption1132 CHAT_LINKS = onOff("CHAT_LINKS", "options.chat.links", Options::chatLinks);
    public static final SettingOption1132 CHAT_OPACITY = slider("CHAT_OPACITY", "options.chat.opacity", 0, 1, 0, Options::chatOpacity);
    public static final SettingOption1132 CHAT_LINKS_PROMPT = onOff("CHAT_LINKS_PROMPT", "options.chat.links.prompt", Options::chatLinksPrompt);
    public static final SettingOption1132 SNOOPER_ENABLED = onOff("SNOOPER_ENABLED", "options.snooper", null);
    public static final SettingOption1132 FULLSCREEN_RESOLUTION = slider("FULLSCREEN_RESOLUTION", "options.fullscreen.resolution", 0, 0, 1, null);
    public static final SettingOption1132 USE_FULLSCREEN = onOff("USE_FULLSCREEN", "options.fullscreen", Options::fullscreen);
    public static final SettingOption1132 ENABLE_VSYNC = onOff("ENABLE_VSYNC", "options.vsync", Options::enableVsync);
    public static final SettingOption1132 USE_VBO = onOff("USE_VBO", "options.vbo", null);
    public static final SettingOption1132 TOUCHSCREEN = onOff("TOUCHSCREEN", "options.touchscreen", Options::touchscreen);
    public static final SettingOption1132 CHAT_SCALE = slider("CHAT_SCALE", "options.chat.scale", 0, 1, 0, Options::chatScale);
    public static final SettingOption1132 CHAT_WIDTH = slider("CHAT_WIDTH", "options.chat.width", 0, 1, 0, Options::chatWidth);
    public static final SettingOption1132 CHAT_HEIGHT_FOCUSED = slider("CHAT_HEIGHT_FOCUSED", "options.chat.height.focused", 0, 1, 0, Options::chatHeightFocused);
    public static final SettingOption1132 CHAT_HEIGHT_UNFOCUSED = slider("CHAT_HEIGHT_UNFOCUSED", "options.chat.height.unfocused", 0, 1, 0, Options::chatHeightUnfocused);
    public static final SettingOption1132 MIPMAP_LEVELS = slider("MIPMAP_LEVELS", "options.mipmapLevels", 0, 4, 1, Options::mipmapLevels);
    public static final SettingOption1132 FORCE_UNICODE_FONT = onOff("FORCE_UNICODE_FONT", "options.forceUnicodeFont", Options::forceUnicodeFont);
    public static final SettingOption1132 REDUCED_DEBUG_INFO = onOff("REDUCED_DEBUG_INFO", "options.reducedDebugInfo", Options::reducedDebugInfo);
    public static final SettingOption1132 ENTITY_SHADOWS = onOff("ENTITY_SHADOWS", "options.entityShadows", Options::entityShadows);
    public static final SettingOption1132 MAIN_HAND = cycle("MAIN_HAND", "options.mainHand", Options::mainHand);
    public static final SettingOption1132 ATTACK_INDICATOR = cycle("ATTACK_INDICATOR", "options.attackIndicator", Options::attackIndicator);
    public static final SettingOption1132 ENABLE_WEAK_ATTACKS = onOff("ENABLE_WEAK_ATTACKS", "options.enableWeakAttacks", null);
    public static final SettingOption1132 SHOW_SUBTITLES = onOff("SHOW_SUBTITLES", "options.showSubtitles", Options::showSubtitles);
    public static final SettingOption1132 REALMS_NOTIFICATIONS = onOff("REALMS_NOTIFICATIONS", "options.realmsNotifications", Options::realmsNotifications);
    public static final SettingOption1132 AUTO_JUMP = onOff("AUTO_JUMP", "options.autoJump", Options::autoJump);
    public static final SettingOption1132 NARRATOR = cycle("NARRATOR", "options.narrator", Options::narrator);
    public static final SettingOption1132 AUTO_SUGGESTIONS = onOff("AUTO_SUGGESTIONS", "options.autoSuggestCommands", Options::autoSuggestions);
    public static final SettingOption1132 BIOME_BLEND_RADIUS = slider("BIOME_BLEND_RADIUS", "options.biomeBlendRadius", 0, 7, 1, Options::biomeBlendRadius);
    public static final SettingOption1132 MOUSE_WHEEL_SENSITIVITY = slider("MOUSE_WHEEL_SENSITIVITY", "options.mouseWheelSensitivity", 1, 10, 0.5F, Options::mouseWheelSensitivity);

    private final String name;
    private final int ordinal = ALL.size();
    private final String key;
    private final boolean isFloat;
    private final boolean isBoolean;
    private final double min;
    private double max;
    private final float step;
    private final Function<Options, OptionInstance<?>> today;

    private SettingOption1132(String name, String key, boolean isFloat, boolean isBoolean, double min, double max, float step, Function<Options, OptionInstance<?>> today) {
        super(key);
        this.name = name;
        this.key = key;
        this.isFloat = isFloat;
        this.isBoolean = isBoolean;
        this.min = min;
        this.max = max;
        this.step = step;
        this.today = today;
        ALL.add(this);
    }

    private static SettingOption1132 onOff(String name, String key, Function<Options, OptionInstance<?>> today) {
        return new SettingOption1132(name, key, false, true, 0, 1, 0, today);
    }

    private static SettingOption1132 cycle(String name, String key, Function<Options, OptionInstance<?>> today) {
        return new SettingOption1132(name, key, false, false, 0, 1, 0, today);
    }

    private static SettingOption1132 slider(String name, String key, double min, double max, float step, Function<Options, OptionInstance<?>> today) {
        return new SettingOption1132(name, key, true, false, min, max, step, today);
    }

    // ------------------------------------------------------------------ the enum

    public static SettingOption1132[] values() {
        return ALL.toArray(new SettingOption1132[0]);
    }

    public static SettingOption1132 valueOf(String name) {
        for (SettingOption1132 o : ALL) if (o.name.equals(name)) return o;
        throw new IllegalArgumentException("No enum constant GameSettings.Options." + name);
    }

    /** {@code byOrdinal}: null for a number no option has. */
    public static SettingOption1132 func_74379_a(int ordinal) {
        return ordinal >= 0 && ordinal < ALL.size() ? ALL.get(ordinal) : null;
    }

    public String name() {
        return name;
    }

    public int ordinal() {
        return ordinal;
    }

    public int func_74381_c() {
        return ordinal;
    }

    @Override
    public String toString() {
        return name;
    }

    // ------------------------------------------------------------------ what kind of setting

    public boolean func_74380_a() {
        return isFloat;
    }

    public boolean func_74382_b() {
        return isBoolean;
    }

    /** Its translation key. */
    public String func_74378_d() {
        return key;
    }

    public double func_198007_e() {
        return min;
    }

    public double func_198009_f() {
        return max;
    }

    public void func_148263_a(float max) {
        this.max = max;
    }

    /** From the value to the place on the slider. */
    public double func_198008_a(double value) {
        return max == min ? 0.0 : Mth.clamp((func_198011_c(value) - min) / (max - min), 0.0, 1.0);
    }

    /** From the place on the slider to the value. */
    public double func_198004_b(double place) {
        return func_198011_c(Mth.lerp(Mth.clamp(place, 0.0, 1.0), min, max));
    }

    /** The nearest value the setting takes. */
    public double func_198011_c(double value) {
        return Mth.clamp(func_198006_d(value), min, max);
    }

    public double func_198006_d(double value) {
        return step > 0 ? step * Math.round(value / step) : value;
    }

    // ------------------------------------------------------------------ GameSettings

    private OptionInstance<?> today(Options options) {
        return today == null ? null : today.apply(options);
    }

    public static double number(Options options, SettingOption1132 option) {
        OptionInstance<?> now = option.today(options);
        return now != null && now.get() instanceof Number n ? n.doubleValue() : 0.0;
    }

    @SuppressWarnings("unchecked")
    public static void setNumber(Options options, SettingOption1132 option, double value) {
        OptionInstance<?> now = option.today(options);
        if (now == null) return;
        if (now.get() instanceof Integer) ((OptionInstance<Integer>) now).set((int) Math.round(value));
        else if (now.get() instanceof Double) ((OptionInstance<Double>) now).set(value);
    }

    /** {@code setOptionValue(option, by)}: the next value, or the other one of two; the settings are saved. */
    public static void next(Options options, SettingOption1132 option, int by) {
        OptionInstance<?> now = option.today(options);
        if (now != null && !option.isFloat && now.createButton(options, 0, 0, 150) instanceof AbstractButton button) button.onPress();
        options.save();
    }

    public static boolean isOn(Options options, SettingOption1132 option) {
        OptionInstance<?> now = option.today(options);
        return now != null && Boolean.TRUE.equals(now.get());
    }

    /** {@code getKeyBinding(option)}: the button's text, the name with the value. */
    public static String text(Options options, SettingOption1132 option) {
        OptionInstance<?> now = option.today(options);
        return now == null ? I18n.get(option.key) + ": " + I18n.get("options.off") : now.createButton(options, 0, 0, 150).getMessage().getString();
    }

    // ------------------------------------------------------------------ buttons and sliders

    @Override
    public Component getMessage(Options options) {
        return Gui1152.literal(text(options, this));
    }

    @Override
    public AbstractWidget createButton(Options options, int x, int y, int width) {
        return isFloat ? slider(this).createButton(options, x, y, width)
                : new OptionButton1165(x, y, width, 20, this, getMessage(options), pressed -> {
                    next(options, this, 1);
                    pressed.setMessage(getMessage(options));
                });
    }

    /** What the slider widget of the later versions asks. */
    public static ProgressOption1165 slider(SettingOption1132 option) {
        return new ProgressOption1165(option.key, option.min, option.max, option.step, options -> number(options, option),
                (options, value) -> setNumber(options, option, value), (options, self) -> option.getMessage(options));
    }

    /** The option of a button, null for a button of a later version's option. */
    public static SettingOption1132 of(OptionButton1165 button) {
        return button.getOption() instanceof SettingOption1132 option ? option : null;
    }

    public static Options options() {
        return Minecraft.getInstance().options;
    }

    public static Button.OnPress noPress() {
        return button -> {};
    }
}
