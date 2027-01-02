package legacyconnector.v1_12_2.net.minecraft.client.network;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.network.NetworkManager;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;

/**
 * The client's connection to the server ({@code Minecraft.getConnection()}, {@code player.connection}): one handle over the game's
 * connection. Packets mods send go out as their modern counterparts (mod channel payloads through the channel bridge); the tab list
 * entries are views of the game's.
 */
public class NetHandlerPlayClient implements legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient {
    public static final NetHandlerPlayClient mcc$INSTANCE = new NetHandlerPlayClient(null, null, null, null);
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Network");
    private static final java.util.Set<String> UNSENDABLE = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Phantom: the server's player limit (redirected to {@link #mcc$get$currentServerMaxPlayers}). */
    @Deprecated
    public int currentServerMaxPlayers;
    /** Phantom: the client world (redirected to {@link #mcc$get$world}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient world;
    /** The screen to return to when the connection closes. */
    public legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen guiScreenServer;
    private final com.mojang.authlib.GameProfile profile;
    private final legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ClientAdvancementManager advancementManager =
            new legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ClientAdvancementManager(null);

    /** A handler a mod makes itself (fake client worlds): it talks to the game's connection. */
    public NetHandlerPlayClient(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc, legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen screen,
            NetworkManager manager, com.mojang.authlib.GameProfile profile) {
        this.guiScreenServer = screen;
        this.profile = profile;
    }

    private static net.minecraft.client.multiplayer.ClientPacketListener modern() {
        return net.minecraft.client.Minecraft.getInstance().getConnection();
    }

    /** Sends a packet to the server: mod channel payloads through the channel bridge, vanilla packets as their modern equivalent. */
    public void sendPacket(Packet<?> packet) {
        if (packet == null) return;
        if (packet instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal.FMLProxyPacket fml) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.FmlChannelBridge1122.send(fml,
                    legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.FMLOutboundHandler.OutboundTarget.TOSERVER, null);
            return;
        }
        var connection = modern();
        if (packet instanceof legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketChatMessage chat) {
            org.kylebeep.legacyconnector.v1_12_2.client.ChatLines1122.send(chat.getMessage(), false);
            return;
        }
        var modernPacket = packet.mcc$modern();
        if (modernPacket != null && connection != null) {
            // sent while a click runs: after the client's own packet, as 1.12 ordered them
            if (!org.kylebeep.legacyconnector.core.AfterClick.later(() -> connection.send(modernPacket))) connection.send(modernPacket);
        } else if (modernPacket == null && UNSENDABLE.add(packet.getClass().getName())) {
            LOG.warn("A legacy {} has no modern counterpart and is not sent", packet.getClass().getName());
        }
    }

    public NetworkManager getNetworkManager() {
        var connection = modern();
        return connection == null ? null : NetworkManager.mcc$of(connection.getConnection());
    }

    public com.mojang.authlib.GameProfile getGameProfile() {
        if (profile != null) return profile;
        var connection = modern();
        return connection == null ? net.minecraft.client.Minecraft.getInstance().getGameProfile() : connection.getLocalGameProfile();
    }

    /** The tab list entries of the players on the server. */
    public Collection<NetworkPlayerInfo> getPlayerInfoMap() {
        return new ArrayList<>(mcc$get$playerInfoMap(this).values());
    }

    public NetworkPlayerInfo getPlayerInfo(UUID id) {
        return id == null ? null : mcc$get$playerInfoMap(this).get(id);
    }

    public NetworkPlayerInfo getPlayerInfo(String name) {
        if (name == null) return null;
        for (NetworkPlayerInfo info : mcc$get$playerInfoMap(this).values()) if (name.equals(info.getGameProfile().getName())) return info;
        return null;
    }

    public legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ClientAdvancementManager getAdvancementManager() {
        return advancementManager;
    }

    /** The integrated server's limit in single player; servers do not tell the client theirs any more (20, 1.12's default). */
    public static int mcc$get$currentServerMaxPlayers(NetHandlerPlayClient h) {
        var server = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
        return server != null ? server.getMaxPlayers() : 20;
    }

    public static void mcc$set$currentServerMaxPlayers(NetHandlerPlayClient h, int value) {
        // the server owns it
    }

    public static legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient mcc$get$world(NetHandlerPlayClient h) {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$world(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
    }

    public static void mcc$set$world(NetHandlerPlayClient h, legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient value) {
        // the game owns the world
    }

    /** A close-window packet a mod hands to the client: the open container screen closes. */
    public void handleCloseWindow(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCloseWindow packet) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        Runnable close = () -> {
            if (mc.player != null) mc.player.clientSideCloseContainer();
        };
        if (mc.isSameThread()) close.run();
        else mc.execute(close);
    }

    /**
     * A chunk packet a mod hands to the client: the client takes the chunk over (always the whole of it). Only a packet made from a chunk says anything:
     * one read back from 1.12.2's bytes stays empty, since the packet is never written in that form here.
     */
    public void handleChunkData(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketChunkData packet) {
        if (!(packet.mcc$modern() instanceof net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket chunk)) return;
        onClientThread(() -> {
            var connection = modern();
            if (connection != null) connection.handleLevelChunkWithLight(chunk);
        });
    }

    /**
     * A respawn packet a mod hands to the client (a mod that moves players between dimensions itself): the client makes the dimension's world, if it is
     * another one, and a new player in it, and takes the game mode. The packet is made here and not by its own {@code mcc$modern}, which asks the server
     * for the dimension: a client of a remote server has none.
     */
    public void handleRespawn(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketRespawn packet) {
        onClientThread(() -> {
            var connection = modern();
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (connection == null || level == null) return;
            int id = packet.getDimensionID();
            var key = id == 0 ? net.minecraft.world.level.Level.OVERWORLD : id == -1 ? net.minecraft.world.level.Level.NETHER
                    : id == 1 ? net.minecraft.world.level.Level.END : org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.levelKey(id);
            net.minecraft.core.Holder<net.minecraft.world.level.dimension.DimensionType> type = level.dimensionTypeRegistration();
            if (key != level.dimension()) {
                type = org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.clientType(connection.registryAccess(), id);
                if (type == null) {
                    LOG.warn("The client was told to enter dimension {}, which it does not know ({})", id, key.location());
                    return;
                }
            }
            var mode = packet.getGameType() == null || packet.getGameType().mcc$modern() == null ? net.minecraft.world.level.GameType.SURVIVAL : packet.getGameType().mcc$modern();
            // the seed only blurs biome borders for the client; 1.12.2 used 0 for it
            var info = new net.minecraft.network.protocol.game.CommonPlayerSpawnInfo(type, key, 0L, mode, null, false,
                    packet.getWorldType() == legacyconnector.v1_12_2.net.minecraft.world.WorldType.FLAT, java.util.Optional.empty(), 0);
            connection.handleRespawn(new net.minecraft.network.protocol.game.ClientboundRespawnPacket(info,
                    net.minecraft.network.protocol.game.ClientboundRespawnPacket.KEEP_ALL_DATA));
        });
    }

    private static void onClientThread(Runnable work) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.isSameThread()) work.run();
        else mc.execute(work);
    }

    /** A chat packet a mod hands to the client: chat and system messages go to the chat, game info to the action bar. */
    public void handleChat(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketChat packet) {
        if (packet == null || packet.getChatComponent() == null) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        var text = packet.getChatComponent().mcc$modern();
        Runnable show = () -> {
            if (packet.getType() == legacyconnector.v1_12_2.net.minecraft.util.text.ChatType.GAME_INFO) mc.gui.setOverlayMessage(text, false);
            else mc.gui.getChat().addMessage(text);
        };
        if (mc.isSameThread()) show.run();
        else mc.execute(show);
    }

    /**
     * A tile entity update a mod hands to the client: the vanilla kinds (spawner, command block, beacon, skull, flower pot, banner,
     * structure block, end gateway, sign, shulker box, bed) load the tag, any other goes to the tile entity's {@code onDataPacket}.
     */
    public void handleUpdateTileEntity(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity packet) {
        if (packet == null || packet.getPos() == null) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        Runnable apply = () -> {
            var world = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$world(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
            if (world == null || !world.isBlockLoaded(packet.getPos())) return;
            var te = world.getTileEntity(packet.getPos());
            if (te == null) return;
            te.mcc$take(getNetworkManager(), packet);
        };
        if (mc.isSameThread()) apply.run();
        else mc.execute(apply);
    }

    /** Phantom: whether the server has put the player into the world ({@link #mcc$get$doneLoadingTerrain}). */
    @Deprecated
    private boolean doneLoadingTerrain;
    private boolean mcc$ownDoneLoadingTerrain;

    /** Of the game's connection: the screen it shows until then is gone. A handler of a mod's own has what the mod set. */
    public static boolean mcc$get$doneLoadingTerrain(NetHandlerPlayClient h) {
        if (h != mcc$INSTANCE) return h.mcc$ownDoneLoadingTerrain;
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.player != null && !(mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen);
    }

    /** Kept for a mod's own handler; the game's connection goes on answering what the game shows. */
    public static void mcc$set$doneLoadingTerrain(NetHandlerPlayClient h, boolean value) {
        h.mcc$ownDoneLoadingTerrain = value;
    }

    /** Weather, game mode, credits, ...: a packet a mod hands to the client is handled as the modern packet it describes. */
    public void handleChangeGameState(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketChangeGameState packet) {
        org.kylebeep.legacyconnector.v1_8_9.bridge.ClientPackets189.handle(packet);
    }

    public void handleEntityHeadLook(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityHeadLook packet) {
        org.kylebeep.legacyconnector.v1_8_9.bridge.ClientPackets189.handle(packet);
    }

    public void handleEntityMovement(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntity packet) {
        org.kylebeep.legacyconnector.v1_8_9.bridge.ClientPackets189.handle(packet);
    }

    public void handleEntityTeleport(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityTeleport packet) {
        org.kylebeep.legacyconnector.v1_8_9.bridge.ClientPackets189.handle(packet);
    }

    /** Changes the tab list by the entries of the packet. */
    public void handlePlayerListItem(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketPlayerListItem packet) {
        org.kylebeep.legacyconnector.v1_8_9.bridge.ClientPackets189.listItem(packet);
    }

    public void handleSpawnPlayer(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnPlayer packet) {
        org.kylebeep.legacyconnector.v1_8_9.bridge.ClientPackets189.handle(packet);
    }

    /** Closes the connection with the packet's reason. */
    @Override
    public void handleDisconnect(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketDisconnect packet) {
        var connection = modern();
        if (connection != null) {
            connection.getConnection().disconnect(packet.getReason() == null ? net.minecraft.network.chat.Component.empty() : packet.getReason().mcc$modern());
        }
    }

    /** A packet a mod hands to the client is handled as the modern packet it describes, on the client thread as in 1.12.2. */
    @SuppressWarnings("unchecked")
    private void mcc$handle(Packet<?> packet) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (!mc.isSameThread()) {
            mc.execute(() -> mcc$handle(packet));
            return;
        }
        var connection = modern();
        var described = packet.mcc$modern();
        if (connection == null || described == null) return;
        if (described instanceof net.minecraft.network.protocol.game.ClientboundBundlePacket bundle) connection.handleBundlePacket(bundle);
        else ((net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener>) described).handle(connection);
    }

    @Override
    public void handleTeams(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketTeams packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleOpenWindow(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketOpenWindow packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleWindowItems(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketWindowItems packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleDestroyEntities(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketDestroyEntities packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleScoreboardObjective(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketScoreboardObjective packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleDisplayObjective(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketDisplayObjective packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleMoveVehicle(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketMoveVehicle packet) {
        mcc$handle(packet);
    }

    @Override
    public void handlePlayerListHeaderFooter(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketPlayerListHeaderFooter packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleUpdateBossInfo(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateBossInfo packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleUpdateScore(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateScore packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleAdvancementInfo(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketAdvancementInfo packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleAnimation(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketAnimation packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleBlockAction(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketBlockAction packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleBlockBreakAnim(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketBlockBreakAnim packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleBlockChange(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketBlockChange packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleCamera(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCamera packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleCollectItem(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCollectItem packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleServerDifficulty(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketServerDifficulty packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleCustomPayload(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleEffect(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEffect packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleEntityAttach(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityAttach packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleEntityEffect(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityEffect packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleEntityEquipment(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityEquipment packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleEntityProperties(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityProperties packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleEntityStatus(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityStatus packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleEntityVelocity(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityVelocity packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleExplosion(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketExplosion packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleHeldItemChange(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketHeldItemChange packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleJoinGame(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketJoinGame packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleKeepAlive(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketKeepAlive packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleMaps(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketMaps packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleMultiBlockChange(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketMultiBlockChange packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleParticles(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketParticles packet) {
        mcc$handle(packet);
    }

    @Override
    public void handlePlayerAbilities(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketPlayerAbilities packet) {
        mcc$handle(packet);
    }

    @Override
    public void handlePlayerPosLook(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketPlayerPosLook packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleRecipeBook(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketRecipeBook packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleRemoveEntityEffect(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketRemoveEntityEffect packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleResourcePack(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketResourcePackSend packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleSelectAdvancementsTab(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSelectAdvancementsTab packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleSetExperience(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSetExperience packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleSetPassengers(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSetPassengers packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleSetSlot(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSetSlot packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleSoundEffect(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSoundEffect packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleSpawnGlobalEntity(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnGlobalEntity packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleSpawnMob(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnMob packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleSpawnExperienceOrb(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnExperienceOrb packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleSpawnPainting(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnPainting packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleSpawnObject(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnObject packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleSpawnPosition(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnPosition packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleStatistics(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketStatistics packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleTabComplete(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketTabComplete packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleTimeUpdate(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketTimeUpdate packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleTitle(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketTitle packet) {
        mcc$handle(packet);
    }

    @Override
    public void processChunkUnload(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUnloadChunk packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleUpdateHealth(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateHealth packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleUseBed(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUseBed packet) {
        mcc$handle(packet);
    }

    @Override
    public void handleWorldBorder(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketWorldBorder packet) {
        mcc$handle(packet);
    }

    /** 1.12.2 applied the values to the entity's data manager by their numbers. */
    @Override
    public void handleEntityMetadata(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityMetadata packet) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (!mc.isSameThread()) {
            mc.execute(() -> handleEntityMetadata(packet));
            return;
        }
        var world = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$world(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
        var entity = world == null ? null : world.getEntityByID(packet.getEntityId());
        if (entity != null && packet.getDataManagerEntries() != null) entity.getDataManager().setEntryValues(packet.getDataManagerEntries());
    }

    /** The connection was closed: leaves the server with the reason. */
    @Override
    public void onDisconnect(ITextComponent reason) {
        var connection = modern();
        if (connection != null) {
            connection.getConnection().disconnect(reason == null ? net.minecraft.network.chat.Component.empty() : reason.mcc$modern());
        }
    }

    // ---- gap batch (kept together at the end)

    /** Phantom: the client this handler belongs to. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.Minecraft client;
    /** Phantom: the tab list entries by player id (a snapshot of the game's). */
    @Deprecated
    public java.util.Map<UUID, NetworkPlayerInfo> playerInfoMap;

    public static legacyconnector.v1_12_2.net.minecraft.client.Minecraft mcc$get$client(NetHandlerPlayClient h) {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
    }

    public static java.util.Map<UUID, NetworkPlayerInfo> mcc$get$playerInfoMap(NetHandlerPlayClient h) {
        var connection = modern();
        Collection<net.minecraft.client.multiplayer.PlayerInfo> online = connection == null ? List.of() : connection.getOnlinePlayers();
        h.mcc$players.follow(connection, online, info -> info.getProfile().getId(), NetworkPlayerInfo::mcc$of);
        return h.mcc$players.map;
    }

    private final PlayerInfos<net.minecraft.client.multiplayer.PlayerInfo, NetworkPlayerInfo> mcc$players = new PlayerInfos<>();

    /** The handler's own map of players: it follows who joins and leaves, and keeps what a mod puts in it or takes out. */
    static final class PlayerInfos<M, V> {
        final java.util.Map<UUID, V> map = new java.util.concurrent.ConcurrentHashMap<>();
        private final java.util.Map<UUID, M> known = new java.util.HashMap<>();
        private java.lang.ref.WeakReference<Object> connection = new java.lang.ref.WeakReference<>(null);

        /** @param of the connection the players are on: a new one begins with an empty map */
        synchronized void follow(Object of, Collection<M> online, java.util.function.Function<M, UUID> id, java.util.function.Function<M, V> view) {
            if (connection.get() != of) {
                connection = new java.lang.ref.WeakReference<>(of);
                map.clear();
                known.clear();
            }
            var now = new java.util.HashSet<UUID>();
            for (M player : online) {
                UUID key = id.apply(player);
                now.add(key);
                if (known.put(key, player) == player) continue; // one who came back has a new entry
                V made = view.apply(player);
                if (made != null) map.put(key, made);
            }
            known.keySet().removeIf(key -> {
                if (now.contains(key)) return false;
                map.remove(key);
                return true;
            });
        }
    }

    /** 1.9 to 1.12's sound by name ({@code SPacketCustomSound}): one that no sound event is registered for plays too. Mods call it to play their own. */
    public void handleCustomSound(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomSound packet) {
        if (packet == null) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        Runnable play = () -> legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getSoundHandler().playSound(
                new legacyconnector.v1_12_2.net.minecraft.client.audio.PositionedSoundRecord(
                        new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(packet.getSoundName()), packet.getCategory(), packet.getVolume(),
                        packet.getPitch(), false, 0, legacyconnector.v1_12_2.net.minecraft.client.audio.ISound.AttenuationType.LINEAR,
                        (float) packet.getX(), (float) packet.getY(), (float) packet.getZ()));
        if (mc.isSameThread()) play.run();
        else mc.execute(play);
    }
}
