package org.kylebeep.legacyconnector.v1_7_10.bridge;

import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Coremod hook places of {@code initializeConnectionToPlayer}, with which 1.7.10 and 1.12.2 let a player into the world; in 1.21 {@code PlayerList.placeNewPlayer}
 * (mixin {@code PlayerJoinHookMixin}). Values: the player list, the connection, the player and its handler, of the version the hook is for.
 */
public final class CoremodSitesJoin {
    private CoremodSitesJoin() {}

    private static final String METHOD = ".initializeConnectionToPlayer(Lnet/minecraft/network/NetworkManager;Lnet/minecraft/entity/player/EntityPlayerMP;Lnet/minecraft/network/NetHandlerPlayServer;)V#";
    private static final String OLD = "net/minecraft/server/management/ServerConfigurationManager" + METHOD, NEW = "net/minecraft/server/management/PlayerList" + METHOD;
    private static final Class<?>[] OLD_VALUES = {legacyconnector.v1_7_10.net.minecraft.server.management.ServerConfigurationManager.class,
            legacyconnector.v1_7_10.net.minecraft.network.NetworkManager.class, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.class,
            legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer.class};
    private static final Class<?>[] NEW_VALUES = {legacyconnector.v1_12_2.net.minecraft.server.management.PlayerList.class,
            legacyconnector.v1_12_2.net.minecraft.network.NetworkManager.class, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.class,
            legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer.class};

    /** First thing: true leaves the player out. */
    public static final Site COMES_1710 = CoremodSites.site("player joins (start)", OLD_VALUES, OLD + "head-cancel").returns(boolean.class);
    public static final Site COMES_1122 = CoremodSites.site("player joins (start, 1.12.2)", NEW_VALUES, NEW + "head-cancel").returns(boolean.class);
    /** The client knows its world, right before it is told the hotbar slot: true ends the method there. */
    public static final Site HELD_1122 = CoremodSites.site("player joins (before the held slot, 1.12.2)", NEW_VALUES,
            NEW + "before:new net/minecraft/network/play/server/SPacketHeldItemChange(I)V").returns(boolean.class);
    /** Last thing. */
    public static final Site CAME_1710 = CoremodSites.site("player joined", OLD_VALUES, OLD + "tail").returns(void.class);
    public static final Site CAME_1122 = CoremodSites.site("player joined (1.12.2)", NEW_VALUES, NEW + "tail").returns(void.class);

    public static void touch() {}

    public static boolean comes(Connection connection, ServerPlayer player) {
        return asks(COMES_1710, old(COMES_1710, connection, player)) | asks(COMES_1122, recent(COMES_1122, connection, player));
    }

    public static boolean beforeHeld(Connection connection, ServerPlayer player) {
        return asks(HELD_1122, recent(HELD_1122, connection, player));
    }

    public static void came(Connection connection, ServerPlayer player) {
        Object[] a = old(CAME_1710, connection, player), b = recent(CAME_1122, connection, player);
        if (a != null) CAME_1710.fire(a);
        if (b != null) CAME_1122.fire(b);
    }

    private static boolean asks(Site site, Object[] values) {
        return values != null && site.cancels(values);
    }

    private static Object[] old(Site site, Connection connection, ServerPlayer player) {
        if (!site.listed() || !site.active() || !(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP view)) return null;
        var server = legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.getServer();
        return new Object[] {server == null ? null : server.getConfigurationManager(), legacyconnector.v1_7_10.net.minecraft.network.NetworkManager.mcc$of(connection), view,
                legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.mcc$get$playerNetServerHandler(view)};
    }

    private static Object[] recent(Site site, Connection connection, ServerPlayer player) {
        if (!site.listed() || !site.active() || !(org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(player)
                instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP view)) return null;
        var server = legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance();
        return new Object[] {server == null ? null : server.getPlayerList(), legacyconnector.v1_12_2.net.minecraft.network.NetworkManager.mcc$of(connection), view,
                legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.mcc$get$connection(view)};
    }
}
