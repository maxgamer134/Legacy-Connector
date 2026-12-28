package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.Base64;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import org.joml.Matrix4f;

/** The client-only 1.19.2 members of {@link ProbeGaps1192} (stage C rows, {@code forward/1.19.2/mc-calls.tsv}). */
public final class ProbeClientGaps1192 {
    private ProbeClientGaps1192() {
    }

    /** 1.19.2's {@code ServerData.pinged}: whether a ping was started; 1.20 keeps the ping's state, which is INITIAL until then. */
    public static boolean pinged(ServerData data) {
        return data.state() != ServerData.State.INITIAL;
    }

    /** Setting 1.19.2's {@code ServerData.pinged}: false asks for a new ping (INITIAL), true marks it started. */
    public static void setPinged(ServerData data, boolean pinged) {
        if (!pinged) data.setState(ServerData.State.INITIAL);
        else if (data.state() == ServerData.State.INITIAL) data.setState(ServerData.State.PINGING);
    }

    /** {@code ServerData.getIconB64()}: 1.19.4 keeps the icon as bytes; the old form was their Base64 text (null without an icon). */
    @Nullable
    public static String iconB64(ServerData data) {
        byte[] icon = data.getIconBytes();
        return icon == null ? null : Base64.getEncoder().encodeToString(icon);
    }

    /** {@code ServerData.setIconB64(text)}: the icon from its Base64 text (null clears it; text that is not Base64 clears it too). */
    public static void setIconB64(ServerData data, @Nullable String text) {
        byte[] icon = null;
        if (text != null) {
            try {
                icon = Base64.getDecoder().decode(text.replace("\n", "").replace("\r", ""));
            } catch (IllegalArgumentException e) {
                icon = null;
            }
        }
        data.setIconBytes(icon);
    }

    /** 1.19.2's {@code CycleButton.getTooltip()}: the tooltip's lines (1.19.3 made it a {@link Tooltip} the widget shows itself). */
    public static List<FormattedCharSequence> cycleTooltip(CycleButton<?> button) {
        Tooltip tooltip = button.getTooltip();
        return tooltip == null ? List.of() : tooltip.toCharSequence(Minecraft.getInstance());
    }

    /** {@code AbstractClientPlayer.isSkinLoaded()}: 1.20.2 always has a skin to show (the default until the player's own arrives). */
    public static boolean skinLoaded(AbstractClientPlayer player) {
        return true;
    }

    /** {@code Lighting.setupNetherLevel(matrix)}: 1.20 sets the nether lighting without the matrix. */
    public static void setupNetherLevel(Matrix4f matrix) {
        com.mojang.blaze3d.platform.Lighting.setupNetherLevel();
    }

    /**
     * {@code ClientChatReceivedEvent.getPlayerChatMessage()}: NeoForge keeps it on the player-chat event only. 1.19.2 gave every other line (a system
     * message, disguised chat) an unsigned message from the system with the line as its content, never null.
     */
    @Nullable
    public static PlayerChatMessage playerChatMessage(ClientChatReceivedEvent event) {
        if (event instanceof ClientChatReceivedEvent.Player player) return player.getPlayerChatMessage();
        return PlayerChatMessage.system(event.getMessage().getString()).withUnsignedContent(event.getMessage());
    }

    /** {@code FontManager.reloadListener} (1.19.2 kept a separate listener; since 1.19.3 the font manager is the reload listener itself). */
    public static net.minecraft.server.packs.resources.PreparableReloadListener fontReloadListener(net.minecraft.client.gui.font.FontManager manager) {
        return manager;
    }

    private static volatile net.minecraft.client.resources.ClientPackSource clientPackSource;

    /**
     * {@code Minecraft.getClientPackSource()} (1.19.3 dropped the field; the game builds its pack source once for the pack repository). A source for the
     * same folder: mods asked it for the vanilla pack ({@code getVanillaPack()}), whose contents are the game's own.
     */
    public static net.minecraft.client.resources.ClientPackSource clientPackSource(Minecraft mc) {
        net.minecraft.client.resources.ClientPackSource s = clientPackSource;
        if (s == null) {
            synchronized (ProbeClientGaps1192.class) {
                s = clientPackSource;
                if (s == null) clientPackSource = s = new net.minecraft.client.resources.ClientPackSource(mc.getResourcePackDirectory(), mc.directoryValidator());
            }
        }
        return s;
    }

    /** 1.19.2's {@code BakedGlyph} took its three render types one by one (1.19.3 holds them in {@code GlyphRenderTypes}). */
    public static net.minecraft.client.gui.font.GlyphRenderTypes glyphRenderTypes(net.minecraft.client.renderer.rendertype.RenderType normal,
            net.minecraft.client.renderer.rendertype.RenderType seeThrough, net.minecraft.client.renderer.rendertype.RenderType polygonOffset) {
        return new net.minecraft.client.gui.font.GlyphRenderTypes(normal, seeThrough, polygonOffset);
    }
}
