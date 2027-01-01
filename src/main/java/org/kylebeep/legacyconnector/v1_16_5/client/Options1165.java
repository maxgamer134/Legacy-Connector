package org.kylebeep.legacyconnector.v1_16_5.client;

import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.NarratorStatus;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.ParticleStatus;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import org.kylebeep.legacyconnector.core.client.OldOptions;

/**
 * Forward stage A1, the 1.16 {@code GameSettings} fields mods read and write directly ({@code options.renderDistance}, {@code guiScale}, {@code fov},
 * ...). 1.19 turned them into {@link OptionInstance}s behind getters of the same name; the {@code $get$}/{@code $set$} rows of
 * {@code forward/1.16.5/mc-calls.tsv} send each field access here. 1.16 kept a few as other types than 1.21.1 does: {@code fov} was a double (an
 * integer since 1.19), {@code fovEffectScale}, {@code screenEffectScale} and {@code entityDistanceScaling} were floats. A written value outside the
 * option's range is refused by the option as it is in 1.21.1; the field of view, sensitivity and brightness were used as written ({@link OldOptions}).
 */
public final class Options1165 {
    private Options1165() {
    }

    /** The game's own options, whose written values the view and the light map use. */
    private static boolean old(Options o) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc != null && mc.options == o;
    }

    private static <T> void put(OptionInstance<T> option, T value) {
        option.set(value);
    }

    public static int renderDistance(Options o) { return o.renderDistance().get(); }
    public static void setRenderDistance(Options o, int v) { put(o.renderDistance(), v); }
    public static int guiScale(Options o) { return o.guiScale().get(); }
    /** Written without resizing the display, as the field was ({@code VideoOptions1182.writeGuiScale}). */
    public static void setGuiScale(Options o, int v) { org.kylebeep.legacyconnector.v1_18_2.client.VideoOptions1182.writeGuiScale(o, v); }
    public static int framerateLimit(Options o) { return o.framerateLimit().get(); }
    public static void setFramerateLimit(Options o, int v) { put(o.framerateLimit(), v); }
    public static int mipmapLevels(Options o) { return o.mipmapLevels().get(); }
    public static void setMipmapLevels(Options o, int v) { put(o.mipmapLevels(), v); }
    public static int biomeBlendRadius(Options o) { return o.biomeBlendRadius().get(); }
    public static void setBiomeBlendRadius(Options o, int v) { put(o.biomeBlendRadius(), v); }

    /** 1.16's field of view was a double (70.0); 1.19 made it an integer. */
    public static double fov(Options o) { return old(o) ? OldOptions.fov(70.0D) : o.fov().get(); }
    public static void setFov(Options o, double v) { if (old(o)) OldOptions.writeFov(v); else put(o.fov(), (int) Math.round(v)); }

    public static double gamma(Options o) { return old(o) ? OldOptions.gamma() : o.gamma().get(); }
    public static void setGamma(Options o, double v) { if (old(o)) OldOptions.gamma((float) v); else put(o.gamma(), v); }
    public static double sensitivity(Options o) { return old(o) ? OldOptions.sensitivity(0.5D) : o.sensitivity().get(); }
    public static void setSensitivity(Options o, double v) { if (old(o)) OldOptions.writeSensitivity(v); else put(o.sensitivity(), v); }
    public static double chatOpacity(Options o) { return o.chatOpacity().get(); }
    public static void setChatOpacity(Options o, double v) { put(o.chatOpacity(), v); }
    public static double chatLineSpacing(Options o) { return o.chatLineSpacing().get(); }
    public static void setChatLineSpacing(Options o, double v) { put(o.chatLineSpacing(), v); }
    public static double textBackgroundOpacity(Options o) { return o.textBackgroundOpacity().get(); }
    public static void setTextBackgroundOpacity(Options o, double v) { put(o.textBackgroundOpacity(), v); }
    public static double chatScale(Options o) { return o.chatScale().get(); }
    public static void setChatScale(Options o, double v) { put(o.chatScale(), v); }
    public static double chatWidth(Options o) { return o.chatWidth().get(); }
    public static void setChatWidth(Options o, double v) { put(o.chatWidth(), v); }
    public static double chatHeightUnfocused(Options o) { return o.chatHeightUnfocused().get(); }
    public static void setChatHeightUnfocused(Options o, double v) { put(o.chatHeightUnfocused(), v); }
    public static double chatHeightFocused(Options o) { return o.chatHeightFocused().get(); }
    public static void setChatHeightFocused(Options o, double v) { put(o.chatHeightFocused(), v); }
    public static double chatDelay(Options o) { return o.chatDelay().get(); }
    public static void setChatDelay(Options o, double v) { put(o.chatDelay(), v); }
    public static double mouseWheelSensitivity(Options o) { return o.mouseWheelSensitivity().get(); }
    public static void setMouseWheelSensitivity(Options o, double v) { put(o.mouseWheelSensitivity(), v); }

    public static float fovEffectScale(Options o) { return o.fovEffectScale().get().floatValue(); }
    public static void setFovEffectScale(Options o, float v) { put(o.fovEffectScale(), (double) v); }
    public static float screenEffectScale(Options o) { return o.screenEffectScale().get().floatValue(); }
    public static void setScreenEffectScale(Options o, float v) { put(o.screenEffectScale(), (double) v); }
    public static float entityDistanceScaling(Options o) { return o.entityDistanceScaling().get().floatValue(); }
    public static void setEntityDistanceScaling(Options o, float v) { put(o.entityDistanceScaling(), (double) v); }

    public static boolean showSubtitles(Options o) { return o.showSubtitles().get(); }
    public static void setShowSubtitles(Options o, boolean v) { put(o.showSubtitles(), v); }
    public static boolean bobView(Options o) { return o.bobView().get(); }
    public static void setBobView(Options o, boolean v) { put(o.bobView(), v); }
    public static boolean reducedDebugInfo(Options o) { return o.reducedDebugInfo().get(); }
    public static void setReducedDebugInfo(Options o, boolean v) { put(o.reducedDebugInfo(), v); }
    public static boolean touchscreen(Options o) { return o.touchscreen().get(); }
    public static void setTouchscreen(Options o, boolean v) { put(o.touchscreen(), v); }
    public static boolean forceUnicodeFont(Options o) { return o.forceUnicodeFont().get(); }
    public static void setForceUnicodeFont(Options o, boolean v) { put(o.forceUnicodeFont(), v); }
    public static boolean chatLinksPrompt(Options o) { return o.chatLinksPrompt().get(); }
    public static void setChatLinksPrompt(Options o, boolean v) { put(o.chatLinksPrompt(), v); }
    public static boolean chatLinks(Options o) { return o.chatLinks().get(); }
    public static void setChatLinks(Options o, boolean v) { put(o.chatLinks(), v); }
    public static boolean chatColors(Options o) { return o.chatColors().get(); }
    public static void setChatColors(Options o, boolean v) { put(o.chatColors(), v); }
    public static boolean autoJump(Options o) { return o.autoJump().get(); }
    public static void setAutoJump(Options o, boolean v) { put(o.autoJump(), v); }
    public static boolean autoSuggestions(Options o) { return o.autoSuggestions().get(); }
    public static void setAutoSuggestions(Options o, boolean v) { put(o.autoSuggestions(), v); }
    public static boolean enableVsync(Options o) { return o.enableVsync().get(); }
    public static void setEnableVsync(Options o, boolean v) { put(o.enableVsync(), v); }
    public static boolean entityShadows(Options o) { return o.entityShadows().get(); }
    public static void setEntityShadows(Options o, boolean v) { put(o.entityShadows(), v); }
    public static boolean invertYMouse(Options o) { return o.invertYMouse().get(); }
    public static void setInvertYMouse(Options o, boolean v) { put(o.invertYMouse(), v); }
    public static boolean discreteMouseScroll(Options o) { return o.discreteMouseScroll().get(); }
    public static void setDiscreteMouseScroll(Options o, boolean v) { put(o.discreteMouseScroll(), v); }
    public static boolean realmsNotifications(Options o) { return o.realmsNotifications().get(); }
    public static void setRealmsNotifications(Options o, boolean v) { put(o.realmsNotifications(), v); }
    public static boolean backgroundForChatOnly(Options o) { return o.backgroundForChatOnly().get(); }
    public static void setBackgroundForChatOnly(Options o, boolean v) { put(o.backgroundForChatOnly(), v); }
    public static boolean fullscreen(Options o) { return o.fullscreen().get(); }
    public static void setFullscreen(Options o, boolean v) { put(o.fullscreen(), v); }
    public static boolean rawMouseInput(Options o) { return o.rawMouseInput().get(); }
    public static void setRawMouseInput(Options o, boolean v) { put(o.rawMouseInput(), v); }
    public static boolean toggleCrouch(Options o) { return o.toggleCrouch().get(); }
    public static void setToggleCrouch(Options o, boolean v) { put(o.toggleCrouch(), v); }
    public static boolean toggleSprint(Options o) { return o.toggleSprint().get(); }
    public static void setToggleSprint(Options o, boolean v) { put(o.toggleSprint(), v); }
    public static boolean hideMatchedNames(Options o) { return o.hideMatchedNames().get(); }
    public static void setHideMatchedNames(Options o, boolean v) { put(o.hideMatchedNames(), v); }

    public static ParticleStatus particles(Options o) { return o.particles().get(); }
    public static void setParticles(Options o, ParticleStatus v) { put(o.particles(), v); }
    public static GraphicsStatus graphicsMode(Options o) { return o.graphicsMode().get(); }
    public static void setGraphicsMode(Options o, GraphicsStatus v) { put(o.graphicsMode(), v); }
    public static HumanoidArm mainHand(Options o) { return o.mainHand().get(); }
    public static void setMainHand(Options o, HumanoidArm v) { put(o.mainHand(), v); }
    public static AttackIndicatorStatus attackIndicator(Options o) { return o.attackIndicator().get(); }
    public static void setAttackIndicator(Options o, AttackIndicatorStatus v) { put(o.attackIndicator(), v); }
    public static CloudStatus renderClouds(Options o) { return o.cloudStatus().get(); }
    public static void setRenderClouds(Options o, CloudStatus v) { put(o.cloudStatus(), v); }
    public static ChatVisiblity chatVisibility(Options o) { return o.chatVisibility().get(); }
    public static void setChatVisibility(Options o, ChatVisiblity v) { put(o.chatVisibility(), v); }
    public static NarratorStatus narratorStatus(Options o) { return o.narrator().get(); }
    public static void setNarratorStatus(Options o, NarratorStatus v) { put(o.narrator(), v); }

    /** 1.16's three ambient occlusion levels are one boolean since 1.19: "on" reads as the default level, MAX ({@link AmbientOcclusionStatus1165}). */
    public static AmbientOcclusionStatus1165 ambientOcclusion(Options o) {
        return o.ambientOcclusion().get() ? AmbientOcclusionStatus1165.MAX : AmbientOcclusionStatus1165.OFF;
    }

    public static void setAmbientOcclusion(Options o, AmbientOcclusionStatus1165 v) {
        put(o.ambientOcclusion(), v != null && v != AmbientOcclusionStatus1165.OFF);
    }
}
