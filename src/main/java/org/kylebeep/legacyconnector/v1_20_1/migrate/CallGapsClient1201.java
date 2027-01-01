package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.realmsclient.dto.RealmsServer;
import com.mojang.util.UndashedUuid;
import net.minecraft.Util;
import net.minecraft.client.gui.components.ImageWidget;
import net.minecraft.resources.ResourceLocation;

/** Client-side 1.20.1 members 1.21.1 removed or reshaped, answered with the 1.21.1 equivalent (forward/1.20.1/mc-calls.tsv). */
public final class CallGapsClient1201 {
    private CallGapsClient1201() {}

    /**
     * 1.20.1 {@code RealmsServer.ownerUUID} was the string of the Realms answer (undashed; empty when absent), 1.21.1 parses it into a UUID.
     * Mods key files on it, so it answers the same string.
     */
    public static String realmsOwnerUuid(RealmsServer server) {
        return server.ownerUUID == null || Util.NIL_UUID.equals(server.ownerUUID) ? "" : UndashedUuid.toString(server.ownerUUID);
    }

    /** 1.20.1 {@code new ImageWidget(width, height, texture)}: the whole texture drawn at that size (1.21.1's texture widget, texture size = widget size). */
    public static ImageWidget imageWidget(int width, int height, ResourceLocation texture) {
        return ImageWidget.texture(width, height, texture, width, height);
    }

    /** 1.20.1 {@code new ImageWidget(x, y, width, height, texture)}. */
    public static ImageWidget imageWidget(int x, int y, int width, int height, ResourceLocation texture) {
        ImageWidget widget = imageWidget(width, height, texture);
        widget.setPosition(x, y);
        return widget;
    }

    /** 1.20.1's field {@code ImageWidget.imageLocation}. */
    public static ResourceLocation imageLocation(ImageWidget widget) {
        return widget instanceof ImageWidget.Texture t ? t.texture : widget instanceof ImageWidget.Sprite s ? s.sprite : null;
    }

    /** A write of {@code ImageWidget.imageLocation}: the widget draws the other picture. (A sprite widget is 1.21.1's own; no 1.20.1 code makes one.) */
    public static void setImageLocation(ImageWidget widget, ResourceLocation texture) {
        if (widget instanceof ImageWidget.Texture t) t.texture = texture;
    }

    /** 1.20.1 {@code ServerData.pinged} (a ping was started for this entry): 1.21.1 keeps the ping's state; any state but the first means started. */
    public static boolean serverPinged(net.minecraft.client.multiplayer.ServerData data) {
        return data.state() != net.minecraft.client.multiplayer.ServerData.State.INITIAL;
    }

    /** A write of {@code ServerData.pinged}: true marks the ping started, false asks for a new one (the server list pings entries in the first state). */
    public static void setServerPinged(net.minecraft.client.multiplayer.ServerData data, boolean pinged) {
        data.setState(pinged ? net.minecraft.client.multiplayer.ServerData.State.PINGING : net.minecraft.client.multiplayer.ServerData.State.INITIAL);
    }

    /**
     * 1.20.1 {@code AbstractClientPlayer.isSkinLoaded()}: the player is in the tab list and its skin textures have arrived. 1.21.1 loads a profile's skin
     * as a future of the skin manager (the same one the player info's skin lookup waits on).
     */
    public static boolean playerSkinLoaded(net.minecraft.client.player.AbstractClientPlayer player) {
        var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(player.getUUID());
        return info != null && skinLoaded(info.getProfile());
    }

    /** Whether the skin manager has finished loading this profile's skin. */
    public static boolean skinLoaded(com.mojang.authlib.GameProfile profile) {
        return net.minecraft.client.Minecraft.getInstance().getSkinManager().getOrLoad(profile).isDone();
    }

    /**
     * 1.20.1's static {@code Minecraft.crash(report)}: print the report, save it under the game directory's crash-reports (or where it was saved
     * already) and exit. 1.21.1 takes the game and its directory; no game is passed, as 1.20.1 did not shut the sound engine down first.
     */
    public static void crash(net.minecraft.CrashReport report) {
        net.minecraft.client.Minecraft.crash(null, net.minecraft.client.Minecraft.getInstance().gameDirectory, report);
    }

    /** 1.20.1's {@code new BelowOrAboveWidgetTooltipPositioner(widget)}: 1.21.1 takes the widget's rectangle. */
    public static net.minecraft.client.gui.navigation.ScreenRectangle widgetRectangle(net.minecraft.client.gui.components.AbstractWidget widget) {
        return widget.getRectangle();
    }

    /**
     * 1.20.1's {@code FontSet.reload(providers)}: 1.21.1 takes each provider with its font-option filter. A 1.20.1 provider list had no filters, so
     * every provider always applies.
     */
    public static java.util.List<com.mojang.blaze3d.font.GlyphProvider.Conditional> unfilteredGlyphProviders(java.util.List<?> providers) {
        java.util.List<com.mojang.blaze3d.font.GlyphProvider.Conditional> out = new java.util.ArrayList<>(providers.size());
        for (Object p : providers) {
            out.add(p instanceof com.mojang.blaze3d.font.GlyphProvider.Conditional c ? c
                    : new com.mojang.blaze3d.font.GlyphProvider.Conditional((com.mojang.blaze3d.font.GlyphProvider) p,
                            net.minecraft.client.gui.font.FontOption.Filter.ALWAYS_PASS));
        }
        return out;
    }

    /** The font options the game's font manager reloads its fonts with (uniform font, Japanese glyph variants), from the current settings. */
    public static java.util.Set<net.minecraft.client.gui.font.FontOption> currentFontOptions() {
        java.util.Set<net.minecraft.client.gui.font.FontOption> set = java.util.EnumSet.noneOf(net.minecraft.client.gui.font.FontOption.class);
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.options == null) return set;
        if (mc.options.forceUnicodeFont().get()) set.add(net.minecraft.client.gui.font.FontOption.UNIFORM);
        if (mc.options.japaneseGlyphVariants().get()) set.add(net.minecraft.client.gui.font.FontOption.JAPANESE_VARIANTS);
        return set;
    }
    /** The client, for a 1.20.1 constructor that took no {@code Minecraft} where 1.21.1's takes one ({@code VideoSettingsScreen(Screen, Options)}). */
    public static net.minecraft.client.Minecraft minecraft() {
        return net.minecraft.client.Minecraft.getInstance();
    }
    /**
     * 1.20.1's {@code ClientLevel.addEntity(id, entity)}: the entity that held that id leaves, then the entity is added (mods put client-only
     * entities into the level with an id of their own). 1.21.1's {@code addEntity(entity)} does the same with the entity's own id.
     */
    public static void addEntity(net.minecraft.client.multiplayer.ClientLevel level, int id, net.minecraft.world.entity.Entity entity) {
        if (id != entity.getId()) level.removeEntity(id, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        level.addEntity(entity);
    }

    /** 1.20.1's {@code ServerData.lan} (a server type since 1.20.2): whether the entry is a LAN world. */
    public static boolean serverLan(net.minecraft.client.multiplayer.ServerData data) {
        return data.isLan();
    }

    /** A write of {@code ServerData.lan}: the entry becomes a LAN entry, or stops being one (a realm stays a realm). */
    public static void setServerLan(net.minecraft.client.multiplayer.ServerData data, boolean lan) {
        if (lan) data.type = net.minecraft.client.multiplayer.ServerData.Type.LAN;
        else if (data.type == net.minecraft.client.multiplayer.ServerData.Type.LAN) data.type = net.minecraft.client.multiplayer.ServerData.Type.OTHER;
    }
}
