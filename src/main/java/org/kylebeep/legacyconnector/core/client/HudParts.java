package org.kylebeep.legacyconnector.core.client;

import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.DisplaySlot;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Forge's HUD elements up to 1.20.1 against the game's GUI layers: which elements Forge drew in a state of the game (only those had events; the layers of
 * today run always and skip their drawing themselves), the level number, which is a layer apart from its bar now, and the HUD text. The parts of the camera
 * layer are {@link CameraOverlays}'s. Render thread only.
 */
public final class HudParts {
    private HudParts() {}

    private static boolean noLevel;
    private static IEventBus registered;

    /** The experience bar was cancelled or switched off: the level number was drawn with it, so it is gone in this frame too. */
    public static void hideLevel() {
        noLevel = true;
    }

    /** After an old mod's listener of NeoForge's own event: up to 1.20.1 the experience bar's overlay had the number in it. */
    static void cancelledBy(Object event) {
        if (event instanceof RenderGuiLayerEvent.Pre pre && pre.isCanceled() && VanillaGuiLayers.EXPERIENCE_BAR.equals(pre.getName())) hideLevel();
    }

    static boolean levelHidden() {
        return noLevel;
    }

    static void newFrame() {
        noLevel = false;
    }

    /** Called by the event bridge of each version. */
    public static synchronized void register(IEventBus bus) {
        if (registered == bus) return;
        registered = bus;
        bus.addListener(EventPriority.HIGHEST, (RenderGuiEvent.Pre e) -> newFrame());
        bus.addListener(EventPriority.HIGHEST, (RenderGuiLayerEvent.Pre e) -> {
            if (noLevel && VanillaGuiLayers.EXPERIENCE_LEVEL.equals(e.getName())) e.setCanceled(true);
        });
    }

    /**
     * What decides which elements are drawn.
     *
     * @param hearts the status rows (survival and adventure, seen through a player's eyes)
     * @param mount  a living entity is ridden: its hearts take the food's place
     * @param jump   a horse is ridden: its jump bar takes the experience's place
     * @param players the player list is held open and has something to list
     * @param debug  the debug screen is open
     * @param fancy  the vignette is on
     * @param nausea the screen wobbles instead of showing the portal
     */
    public record State(boolean hearts, boolean mount, boolean jump, boolean players, boolean debug, boolean fancy, boolean nausea) {
        /** Whether Forge drew the element, named as in its {@code ElementType}, and posted its events. */
        public boolean draws(String element) {
            return switch (element) {
                case "HEALTH", "ARMOR", "AIR" -> hearts;
                case "FOOD" -> hearts && !mount;
                case "HEALTHMOUNT" -> hearts && mount;
                case "JUMPBAR" -> jump;
                // in every game mode: only the drawing of the bar was left out in creative, and mods draw their own HUD in this element's events
                case "EXPERIENCE" -> !jump;
                case "PLAYER_LIST" -> players;
                case "DEBUG" -> debug;
                case "VIGNETTE" -> fancy;
                case "PORTAL" -> !nausea;
                default -> true;
            };
        }
    }

    public static State state() {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || mc.gameMode == null) return new State(true, false, false, true, true, true, false);
        return new State(mc.gameMode.canHurtPlayer() && mc.getCameraEntity() instanceof Player, player.getVehicle() instanceof LivingEntity,
                player.jumpableVehicle() != null, listsPlayers(mc), mc.getDebugOverlay().showDebugScreen(), Minecraft.useFancyGraphics(),
                player.hasEffect(MobEffects.CONFUSION));
    }

    private static boolean listsPlayers(Minecraft mc) {
        KeyMapping key = mc.options.keyPlayerList;
        return key.isDown() && (!mc.isLocalServer() || mc.player.connection.getListedOnlinePlayers().size() > 1
                || mc.level != null && mc.level.getScoreboard().getDisplayObjective(DisplaySlot.LIST) != null);
    }

    /** Forge's HUD text from 1.8 to 1.18.2: left lines from the top left, right lines right-aligned, each on a translucent background. */
    public static void drawText(GuiGraphicsExtractor g, Font font, List<String> left, List<String> right) {
        int top = 2;
        for (String msg : left) {
            if (msg == null) continue;
            g.fill(1, top - 1, 2 + font.width(msg) + 1, top + font.lineHeight - 1, -1873784752);
            g.drawString(font, msg, 2, top, 14737632, false);
            top += font.lineHeight;
        }
        top = 2;
        int width = g.guiWidth();
        for (String msg : right) {
            if (msg == null) continue;
            int w = font.width(msg);
            int x = width - 2 - w;
            g.fill(x - 1, top - 1, x + w + 1, top + font.lineHeight - 1, -1873784752);
            g.drawString(font, msg, x, top, 14737632, false);
            top += font.lineHeight;
        }
    }

    /** 1.7.10's: white with a shadow, ten pixels a line, a null line leaves its place empty. */
    public static void drawText1710(GuiGraphicsExtractor g, Font font, List<String> left, List<String> right) {
        for (int i = 0; i < left.size(); i++) {
            if (left.get(i) != null) g.drawString(font, left.get(i), 2, 2 + i * 10, 0xFFFFFF);
        }
        for (int i = 0; i < right.size(); i++) {
            String msg = right.get(i);
            if (msg != null) g.drawString(font, msg, g.guiWidth() - font.width(msg) - 10, 2 + i * 10, 0xFFFFFF);
        }
    }
}
