package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.Optionull;
import net.minecraft.network.chat.RemoteChatSession;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code ClientboundPlayerInfoPacket} up to 1.19.2: adds players to the clients' player list, changes one of their values or removes them. 1.19.3 split it
 * into an update packet with a set of actions and a remove packet. A mod builds it and hands it to {@code connection.send} or {@code broadcastAll}, some
 * after changing {@link #getEntries()}; so this is a bundle that, when it is sent, holds the one packet its action and entries say now. It is
 * outgoing only: what arrives at a client are 1.21.1's packets.
 */
public class PlayerInfoPacket1192 extends ClientboundBundlePacket {
    /** {@code ClientboundPlayerInfoPacket.Action}. */
    public enum Action {
        ADD_PLAYER, UPDATE_GAME_MODE, UPDATE_LATENCY, UPDATE_DISPLAY_NAME, REMOVE_PLAYER
    }

    /** The old packet's fields, under their old names (mods reach them with accessors). */
    public Action action;
    public List<PlayerUpdate1192> entries;

    /** Up to 1.16: an empty one, without an action. */
    public PlayerInfoPacket1192() {
        this(null, List.<ServerPlayer>of());
    }

    public PlayerInfoPacket1192(Action action, ServerPlayer... players) {
        this(action, Arrays.asList(players));
    }

    /** 1.17 to 1.19.2. */
    public PlayerInfoPacket1192(Action action, Collection<ServerPlayer> players) {
        this(action, (Iterable<ServerPlayer>) players);
    }

    /** Up to 1.16. */
    public PlayerInfoPacket1192(Action action, Iterable<ServerPlayer> players) {
        super(List.of());
        this.action = action;
        this.entries = new ArrayList<>();
        for (ServerPlayer player : players) entries.add(createPlayerUpdate(player));
    }

    /** 1.19.2's {@code createPlayerUpdate(player)}. */
    public static PlayerUpdate1192 createPlayerUpdate(ServerPlayer player) {
        PlayerUpdate1192 update = new PlayerUpdate1192(player.getGameProfile(), player.connection == null ? 0 : player.connection.latency(),
                player.gameMode.getGameModeForPlayer(), player.getTabListDisplayName());
        update.chatSession = Optionull.map(player.getChatSession(), RemoteChatSession::asData);
        return update;
    }

    public List<PlayerUpdate1192> getEntries() {
        return entries;
    }

    public Action getAction() {
        return action;
    }

    @Override
    public Iterable<Packet<? super ClientGamePacketListener>> subPackets() {
        return List.of(packet());
    }

    /** What 1.21.1 sends for this packet. */
    private Packet<ClientGamePacketListener> packet() {
        if (action == Action.REMOVE_PLAYER) return new ClientboundPlayerInfoRemovePacket(entries.stream().map(e -> e.getProfile().getId()).toList());
        ClientboundPlayerInfoUpdatePacket update = new ClientboundPlayerInfoUpdatePacket(switch (action) {
            // a player added up to 1.19.2 was always listed
            case ADD_PLAYER -> EnumSet.allOf(ClientboundPlayerInfoUpdatePacket.Action.class);
            case UPDATE_GAME_MODE -> EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE);
            case UPDATE_LATENCY -> EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY);
            default -> EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME);
        }, List.of());
        update.entries = entries.stream().map(e -> new ClientboundPlayerInfoUpdatePacket.Entry(e.getProfile().getId(), e.getProfile(), true, e.getLatency(),
                e.getGameMode(), e.getDisplayName(), e.chatSession)).toList();
        return update;
    }

    @Override
    public String toString() {
        return "ClientboundPlayerInfoPacket[action=" + action + ", entries=" + entries + "]";
    }
}
