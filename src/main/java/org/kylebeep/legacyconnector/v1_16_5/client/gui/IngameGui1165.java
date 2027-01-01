package org.kylebeep.legacyconnector.v1_16_5.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_18_2.client.gui.ForgeIngameGui1182;
import org.kylebeep.legacyconnector.v1_18_2.client.gui.IIngameOverlay1182;
import org.kylebeep.legacyconnector.v1_18_2.client.gui.OverlayRegistry1182;

/**
 * Forge 36's STATIC members of {@code ForgeIngameGui}: {@code left_height}/{@code right_height} and the {@code render*} flags. Forge 40 made the
 * heights instance fields (the 1.18.2 rows rename both kinds onto {@link ForgeIngameGui1182}'s instance fields, so a 1.16 {@code GETSTATIC} failed to
 * link) and replaced the flags by {@code OverlayRegistry.enableOverlay}. A 1.16 static read or write comes here instead ({@code forward/1.16.5/mc-fields.tsv}
 * for reads, {@code $put$} rows of {@code forward/1.16.5/mc-calls.tsv} for writes); instance access of 1.18.2 jars is untouched.
 * <ul>
 *   <li>The heights are the game's own {@code Gui.leftHeight}/{@code rightHeight}: the bars drawn so far this frame, as Forge 36's statics were.</li>
 *   <li>A flag is the enabled state of the vanilla element standing for its layer ({@link OverlayRegistry1182}); writing {@code false} hides that layer.
 *       Forge 36 recomputed {@code renderFood}, {@code renderHealthMount} and {@code renderJumpBar} from the player's vehicle every frame: those reads
 *       answer that condition too. {@code renderSpectatorTooltip} has no layer of its own (the hotbar draws the spectator menu): kept, without effect.</li>
 * </ul>
 */
public final class IngameGui1165 {
    private IngameGui1165() {}

    private static boolean spectatorTooltip = true;

    // the bar heights

    public static int leftHeight() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.gui != null ? mc.gui.leftHeight + org.kylebeep.legacyconnector.core.client.BareArmorRow.missing() : 39;
    }

    public static void setLeftHeight(int value) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.gui != null) mc.gui.leftHeight = value - org.kylebeep.legacyconnector.core.client.BareArmorRow.missing();
    }

    public static int rightHeight() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.gui != null ? mc.gui.rightHeight : 39;
    }

    public static void setRightHeight(int value) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.gui != null) mc.gui.rightHeight = value;
    }

    // the render flags

    private static boolean enabled(IIngameOverlay1182 element) {
        OverlayRegistry1182.OverlayEntry entry = OverlayRegistry1182.getEntry(element);
        return entry == null || entry.isEnabled();
    }

    private static void enable(IIngameOverlay1182 element, boolean value) {
        OverlayRegistry1182.enableOverlay(element, value);
    }

    private static Object vehicle() {
        Minecraft mc = Minecraft.getInstance();
        return mc == null || mc.player == null ? null : mc.player.getVehicle();
    }

    public static boolean renderVignette() { return enabled(ForgeIngameGui1182.VIGNETTE_ELEMENT); }
    public static void setRenderVignette(boolean v) { enable(ForgeIngameGui1182.VIGNETTE_ELEMENT, v); }

    public static boolean renderHelmet() { return enabled(ForgeIngameGui1182.HELMET_ELEMENT); }
    public static void setRenderHelmet(boolean v) { enable(ForgeIngameGui1182.HELMET_ELEMENT, v); }

    public static boolean renderPortal() { return enabled(ForgeIngameGui1182.PORTAL_ELEMENT); }
    public static void setRenderPortal(boolean v) { enable(ForgeIngameGui1182.PORTAL_ELEMENT, v); }

    public static boolean renderSpectatorTooltip() { return spectatorTooltip; }
    public static void setRenderSpectatorTooltip(boolean v) { spectatorTooltip = v; }

    public static boolean renderHotbar() { return enabled(ForgeIngameGui1182.HOTBAR_ELEMENT); }
    public static void setRenderHotbar(boolean v) { enable(ForgeIngameGui1182.HOTBAR_ELEMENT, v); }

    public static boolean renderCrosshairs() { return enabled(ForgeIngameGui1182.CROSSHAIR_ELEMENT); }
    public static void setRenderCrosshairs(boolean v) { enable(ForgeIngameGui1182.CROSSHAIR_ELEMENT, v); }

    public static boolean renderBossHealth() { return enabled(ForgeIngameGui1182.BOSS_HEALTH_ELEMENT); }
    public static void setRenderBossHealth(boolean v) { enable(ForgeIngameGui1182.BOSS_HEALTH_ELEMENT, v); }

    public static boolean renderHealth() { return enabled(ForgeIngameGui1182.PLAYER_HEALTH_ELEMENT); }
    public static void setRenderHealth(boolean v) { enable(ForgeIngameGui1182.PLAYER_HEALTH_ELEMENT, v); }

    public static boolean renderArmor() { return enabled(ForgeIngameGui1182.ARMOR_LEVEL_ELEMENT); }
    public static void setRenderArmor(boolean v) { enable(ForgeIngameGui1182.ARMOR_LEVEL_ELEMENT, v); }

    public static boolean renderFood() { return vehicle() == null && enabled(ForgeIngameGui1182.FOOD_LEVEL_ELEMENT); }
    public static void setRenderFood(boolean v) { enable(ForgeIngameGui1182.FOOD_LEVEL_ELEMENT, v); }

    public static boolean renderHealthMount() { return vehicle() instanceof LivingEntity && enabled(ForgeIngameGui1182.MOUNT_HEALTH_ELEMENT); }
    public static void setRenderHealthMount(boolean v) { enable(ForgeIngameGui1182.MOUNT_HEALTH_ELEMENT, v); }

    public static boolean renderAir() { return enabled(ForgeIngameGui1182.AIR_LEVEL_ELEMENT); }
    public static void setRenderAir(boolean v) { enable(ForgeIngameGui1182.AIR_LEVEL_ELEMENT, v); }

    public static boolean renderExperiance() { return enabled(ForgeIngameGui1182.EXPERIENCE_BAR_ELEMENT); }
    public static void setRenderExperiance(boolean v) { enable(ForgeIngameGui1182.EXPERIENCE_BAR_ELEMENT, v); }

    public static boolean renderJumpBar() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.player != null && mc.player.jumpableVehicle() != null && enabled(ForgeIngameGui1182.JUMP_BAR_ELEMENT);
    }
    public static void setRenderJumpBar(boolean v) { enable(ForgeIngameGui1182.JUMP_BAR_ELEMENT, v); }

    public static boolean renderObjective() { return enabled(ForgeIngameGui1182.SCOREBOARD_ELEMENT); }
    public static void setRenderObjective(boolean v) { enable(ForgeIngameGui1182.SCOREBOARD_ELEMENT, v); }
}
