package org.kylebeep.legacyconnector.core.client;

import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import org.kylebeep.legacyconnector.v1_12_2.client.DeferredOption;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyOptionValues;
import org.kylebeep.legacyconnector.v1_7_10.client.WrittenOption;

/**
 * The game's options for the legacy {@code GameSettings} of 1.7.10 and 1.12.2, whose public fields were the options themselves: a mod reads what the
 * player chose, and what it writes is the setting. Only plain types here, so the shims never name a client class. Without a client (or before its options
 * are there) a read answers the value it is given and a write does nothing; a write off the render thread is done on it.
 */
public final class OldOptions {
    /** On/off options. */
    public enum Flag {
        CHAT_COLOURS, CHAT_LINKS, CHAT_LINKS_PROMPT, VSYNC, TOUCHSCREEN, UNICODE_FONT, AUTO_JUMP, ENTITY_SHADOWS, SUBTITLES, REDUCED_DEBUG_INFO,
        FULLSCREEN, HIDE_SERVER_ADDRESS, PAUSE_ON_LOST_FOCUS, ADVANCED_TOOLTIPS, CAPE, CLOUDS
    }

    /** Sliders from 0 to 1. */
    public enum Amount {
        CHAT_OPACITY, CHAT_SCALE, CHAT_WIDTH, CHAT_HEIGHT_FOCUSED, CHAT_HEIGHT_UNFOCUSED
    }

    /** Whole numbers. */
    public enum Count {
        FRAMERATE, MIPMAPS, PARTICLES, ATTACK_INDICATOR, OVERRIDE_WIDTH, OVERRIDE_HEIGHT
    }

    /** What a mod wrote to {@code gammaSetting}, which had no limits: 100 made everything bright, and was read back to switch that off again. */
    private static final WrittenOption<Float> GAMMA = new WrittenOption<>();

    /** The old option without a screen, on unless the player's file said otherwise: whether the name of a newly held item shows over the hotbar. */
    private static volatile boolean heldItemNames = true;
    private static boolean listening;

    private OldOptions() {}

    private static Options options() {
        var dist = net.neoforged.fml.loading.FMLEnvironment.dist;
        if (dist == null || !dist.isClient()) return null;
        Minecraft mc = Minecraft.getInstance();
        return mc == null ? null : mc.options;
    }

    private static void write(Consumer<Options> change) {
        try {
            if (options() == null) return;
            Minecraft mc = Minecraft.getInstance();
            Runnable run = () -> {
                try {
                    change.accept(mc.options);
                } catch (RuntimeException | LinkageError e) {
                    // the part of the client the option acts on is not made yet
                }
            };
            if (mc.isSameThread()) run.run();
            else mc.execute(run);
        } catch (RuntimeException | LinkageError e) {
            // no client
        }
    }

    private static OptionInstance<Boolean> option(Options o, Flag flag) {
        return switch (flag) {
            case CHAT_COLOURS -> o.chatColors();
            case CHAT_LINKS -> o.chatLinks();
            case CHAT_LINKS_PROMPT -> o.chatLinksPrompt();
            case VSYNC -> o.enableVsync();
            case TOUCHSCREEN -> o.touchscreen();
            case UNICODE_FONT -> o.forceUnicodeFont();
            case AUTO_JUMP -> o.autoJump();
            case ENTITY_SHADOWS -> o.entityShadows();
            case SUBTITLES -> o.showSubtitles();
            case REDUCED_DEBUG_INFO -> o.reducedDebugInfo();
            case FULLSCREEN -> o.fullscreen();
            default -> null;
        };
    }

    public static boolean get(Flag flag, boolean without) {
        try {
            Options o = options();
            if (o == null) return without;
            return switch (flag) {
                case HIDE_SERVER_ADDRESS -> o.hideServerAddress;
                case PAUSE_ON_LOST_FOCUS -> o.pauseOnLostFocus;
                case ADVANCED_TOOLTIPS -> o.advancedItemTooltips;
                case CAPE -> o.isModelPartEnabled(net.minecraft.world.entity.player.PlayerModelPart.CAPE);
                case CLOUDS -> o.cloudStatus().get() != net.minecraft.client.CloudStatus.OFF;
                default -> option(o, flag).get();
            };
        } catch (RuntimeException | LinkageError e) {
            return without;
        }
    }

    public static void set(Flag flag, boolean value) {
        write(o -> {
            switch (flag) {
                case HIDE_SERVER_ADDRESS -> o.hideServerAddress = value;
                case PAUSE_ON_LOST_FOCUS -> o.pauseOnLostFocus = value;
                case ADVANCED_TOOLTIPS -> o.advancedItemTooltips = value;
                case CAPE -> {
                    var cape = net.minecraft.world.entity.player.PlayerModelPart.CAPE;
                    if (o.isModelPartEnabled(cape) != value) o.toggleModelPart(cape, value);
                }
                case CLOUDS -> {
                    // 1.7.10 had one switch: on is the kind the graphics setting asks for
                    if (value == (o.cloudStatus().get() != net.minecraft.client.CloudStatus.OFF)) return;
                    o.cloudStatus().set(!value ? net.minecraft.client.CloudStatus.OFF : o.graphicsMode().get() == net.minecraft.client.GraphicsStatus.FAST
                            ? net.minecraft.client.CloudStatus.FAST : net.minecraft.client.CloudStatus.FANCY);
                }
                default -> option(o, flag).set(value);
            }
        });
    }

    private static OptionInstance<Double> option(Options o, Amount amount) {
        return switch (amount) {
            case CHAT_OPACITY -> o.chatOpacity();
            case CHAT_SCALE -> o.chatScale();
            case CHAT_WIDTH -> o.chatWidth();
            case CHAT_HEIGHT_FOCUSED -> o.chatHeightFocused();
            case CHAT_HEIGHT_UNFOCUSED -> o.chatHeightUnfocused();
        };
    }

    public static float get(Amount amount, float without) {
        try {
            Options o = options();
            return o == null ? without : option(o, amount).get().floatValue();
        } catch (RuntimeException | LinkageError e) {
            return without;
        }
    }

    /** Kept between 0 and 1: the modern option answers any other value with its default. */
    public static void set(Amount amount, float value) {
        write(o -> option(o, amount).set((double) Math.max(0.0F, Math.min(1.0F, value))));
    }

    public static int get(Count count, int without) {
        try {
            Options o = options();
            if (o == null) return without;
            return switch (count) {
                case FRAMERATE -> o.framerateLimit().get();
                case MIPMAPS -> o.mipmapLevels().get();
                case PARTICLES -> o.particles().get().getId();
                case ATTACK_INDICATOR -> o.attackIndicator().get().getId();
                case OVERRIDE_WIDTH -> o.overrideWidth;
                case OVERRIDE_HEIGHT -> o.overrideHeight;
            };
        } catch (RuntimeException | LinkageError e) {
            return without;
        }
    }

    public static void set(Count count, int value) {
        write(o -> {
            switch (count) {
                case FRAMERATE -> o.framerateLimit().set(framerate(value));
                case MIPMAPS -> o.mipmapLevels().set(Math.max(0, Math.min(4, value)));
                case PARTICLES -> o.particles().set(net.minecraft.client.ParticleStatus.byId(value));
                case ATTACK_INDICATOR -> o.attackIndicator().set(net.minecraft.client.AttackIndicatorStatus.byId(value));
                case OVERRIDE_WIDTH -> o.overrideWidth = value;
                case OVERRIDE_HEIGHT -> o.overrideHeight = value;
            }
        });
    }

    /** The modern option takes tens from 10 to 260, which is without a limit, as in the old games. */
    static int framerate(int value) {
        return Math.max(10, Math.min(260, Math.round(value / 10.0F) * 10));
    }

    /** The mipmap slider: 1.7.10 stitched the textures again when the level changed. */
    public static void mipmapsAndReload(int value) {
        write(o -> {
            int before = o.mipmapLevels().get();
            o.mipmapLevels().set(Math.max(0, Math.min(4, value)));
            int now = o.mipmapLevels().get();
            if (now == before) return;
            Minecraft.getInstance().updateMaxMipLevel(now);
            Minecraft.getInstance().delayTextureReload();
        });
    }

    /** The button of the graphics option: the setting itself, unlike a renderer's write of {@code fancyGraphics}. */
    public static void toggleGraphics() {
        write(o -> {
            int now = o.graphicsMode().get().getId();
            o.graphicsMode().set(net.minecraft.client.GraphicsStatus.byId(LegacyOptionValues.graphicsMode(now == LegacyOptionValues.FAST, now)));
        });
    }

    /** {@code gammaSetting}: what a mod wrote for as long as the option stays where that write left it, else the option. */
    public static float gamma() {
        try {
            Options o = options();
            return o == null ? 0.0F : GAMMA.read(o.gamma().get().floatValue());
        } catch (RuntimeException | LinkageError e) {
            return 0.0F;
        }
    }

    /** The option takes what it can of the value; {@link #lightMap} uses all of it. */
    public static void gamma(float value) {
        write(o -> {
            o.gamma().set(LegacyOptionValues.gamma(value));
            if (!Float.isNaN(value)) GAMMA.write(value, o.gamma().get().floatValue());
        });
    }

    /** {@code mouseSensitivity}: what a mod wrote, also outside today's range ({@link WrittenView}), else the option. */
    public static double sensitivity(double without) {
        try {
            Options o = options();
            return o == null ? without : WrittenView.sensitivity(o.sensitivity().get());
        } catch (RuntimeException | LinkageError e) {
            return without;
        }
    }

    public static void writeSensitivity(double value) {
        write(o -> {
            if (WrittenView.sensitivity(value, o.sensitivity().get())) o.sensitivity().set(value);
        });
    }

    /** {@code fovSetting}, in degrees and not only whole ones: as {@link #sensitivity}. */
    public static double fov(double without) {
        try {
            Options o = options();
            return o == null ? without : WrittenView.fov(o.fov().get());
        } catch (RuntimeException | LinkageError e) {
            return without;
        }
    }

    public static void writeFov(double value) {
        write(o -> {
            if (WrittenView.fov(value, o.fov().get())) o.fov().set((int) value);
        });
    }

    /** The brightness the light map is made with: 1.7.10 and 1.12.2 put {@code gammaSetting} into the same formula as it was, above 1 too. */
    public static float lightMap(float option) {
        return GAMMA.read(option);
    }

    /** What a mod drawing blocks on one of the game's section building threads wrote to {@code ambientOcclusion}: 1.7.10 had one such thread, the client's. */
    private static final ThreadLocal<Integer> SECTION_LIGHT = new ThreadLocal<>();

    private static int modernAmbientOcclusion() {
        try {
            Options o = options();
            return o == null || o.ambientOcclusion().get() ? 2 : 0;
        } catch (RuntimeException | LinkageError e) {
            return 2;
        }
    }

    private static boolean onClientThread() {
        return options() == null || Minecraft.getInstance().isSameThread();
    }

    /** Smooth lighting: 0 off, 1 minimum, 2 maximum. The modern option is on, which reads as 2, or off. */
    public static int ambientOcclusion() {
        if (onClientThread()) return DeferredOption.AMBIENT_OCCLUSION.read(OldOptions::modernAmbientOcclusion);
        Integer own = SECTION_LIGHT.get();
        return own != null ? own : modernAmbientOcclusion();
    }

    /**
     * Mods write it around their own drawing and put it back. The modern option builds every section again on a change, so the write is seen by old
     * code at once and reaches the option with the next task of the client thread, only if it still differs then (see DeferredOption). Written while a
     * section is built it counts for that thread alone.
     */
    public static void ambientOcclusion(int value) {
        if (options() == null) return;
        if (!onClientThread()) {
            if (value == modernAmbientOcclusion()) SECTION_LIGHT.remove();
            else SECTION_LIGHT.set(value);
            return;
        }
        DeferredOption.AMBIENT_OCCLUSION.writeDeferred(value, OldOptions::modernAmbientOcclusion, v -> write(o -> o.ambientOcclusion().set(v != 0)));
    }

    /** The language's code: 1.7.10 wrote the country in capitals ({@code en_US}), 1.11 and later in small letters. */
    public static String language(boolean capitals) {
        String code = "en_us";
        try {
            Options o = options();
            if (o != null && o.languageCode != null) code = o.languageCode;
        } catch (RuntimeException | LinkageError e) {
            // the default
        }
        return capitals ? withCapitals(code) : code;
    }

    static String withCapitals(String code) {
        int at = code.indexOf('_');
        return at < 0 ? code : code.substring(0, at) + code.substring(at).toUpperCase(Locale.ROOT);
    }

    /** The game takes it when it starts the next time, as then: the language of the running game is the language manager's. */
    public static void language(String code) {
        if (code != null) write(o -> o.languageCode = code.toLowerCase(Locale.ROOT));
    }

    /** The address of the last direct connection. */
    public static String lastServer() {
        try {
            Options o = options();
            return o == null || o.lastMpIp == null ? "" : o.lastMpIp;
        } catch (RuntimeException | LinkageError e) {
            return "";
        }
    }

    public static void lastServer(String address) {
        write(o -> o.lastMpIp = address == null ? "" : address);
    }

    /** The pie chart of the debug screen. */
    public static boolean profilerChart() {
        try {
            return options() != null && Minecraft.getInstance().getDebugOverlay().showProfilerChart();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void profilerChart(boolean show) {
        write(o -> {
            if (profilerChart() != show) Minecraft.getInstance().getDebugOverlay().toggleProfilerChart();
        });
    }

    public static boolean heldItemNames() {
        return heldItemNames;
    }

    /** {@code heldItemTooltips}: off leaves out the name over the hotbar (mods that show it themselves write it). */
    public static void heldItemNames(boolean show) {
        heldItemNames = show;
        if (show || options() == null) return;
        synchronized (OldOptions.class) {
            if (listening) return;
            listening = true;
        }
        HeldItemName.listen();
    }

    /** In a class of its own: the event is the client's. */
    private static final class HeldItemName {
        static void listen() {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) -> {
                if (!heldItemNames && event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.SELECTED_ITEM_NAME)) event.setCanceled(true);
            });
        }
    }
}
