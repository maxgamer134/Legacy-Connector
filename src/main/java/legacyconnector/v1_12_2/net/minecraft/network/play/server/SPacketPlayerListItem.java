package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.world.GameType;

/** A change of the tab list: players added or removed, or their game mode, ping or display name; sent as the modern player info packet. */
public class SPacketPlayerListItem implements Packet<INetHandlerPlayClient> {
    private Action action;
    private final List<AddPlayerData> players = new ArrayList<>();
    private final List<net.minecraft.server.level.ServerPlayer> mcc$players = new ArrayList<>();

    public SPacketPlayerListItem() {
    }

    public SPacketPlayerListItem(Action actionIn, EntityPlayerMP... playersIn) {
        this(actionIn, java.util.Arrays.asList(playersIn));
    }

    public SPacketPlayerListItem(Action actionIn, Iterable<EntityPlayerMP> playersIn) {
        this.action = actionIn;
        for (EntityPlayerMP p : playersIn) {
            var sp = p == null ? null : p.mcc$serverPlayer();
            if (sp == null) continue;
            mcc$players.add(sp);
            players.add(new AddPlayerData(sp.getGameProfile(), sp.connection == null ? 0 : sp.connection.latency(), GameType.mcc$of(sp.gameMode.getGameModeForPlayer()),
                    sp.getTabListDisplayName() == null ? null : new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(sp.getTabListDisplayName().getString())));
        }
    }

    public List<AddPlayerData> getEntries() {
        return players;
    }

    public Action getAction() {
        return action;
    }

    private static void writeName(PacketBuffer buf, AddPlayerData player) {
        buf.writeBoolean(player.getDisplayName() != null);
        if (player.getDisplayName() != null) buf.writeTextComponent(player.getDisplayName());
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        action = buf.readEnumValue(Action.class);
        int count = buf.readVarInt();
        for (int i = 0; i < count; i++) {
            var id = buf.readUniqueId();
            // 1.12.2 gave a profile without a name here; today's needs one
            GameProfile profile = new GameProfile(id, action == Action.ADD_PLAYER ? buf.readString(16) : "");
            int ping = 0;
            GameType mode = null;
            ITextComponent name = null;
            switch (action) {
                case ADD_PLAYER -> {
                    int properties = buf.readVarInt();
                    for (int p = 0; p < properties; p++) {
                        String key = buf.readString(32767);
                        String value = buf.readString(32767);
                        profile.getProperties().put(key, buf.readBoolean() ? new Property(key, value, buf.readString(32767)) : new Property(key, value));
                    }
                    mode = GameType.getByID(buf.readVarInt());
                    ping = buf.readVarInt();
                    if (buf.readBoolean()) name = buf.readTextComponent();
                }
                case UPDATE_GAME_MODE -> mode = GameType.getByID(buf.readVarInt());
                case UPDATE_LATENCY -> ping = buf.readVarInt();
                case UPDATE_DISPLAY_NAME -> name = buf.readBoolean() ? buf.readTextComponent() : null;
                case REMOVE_PLAYER -> {}
            }
            players.add(new AddPlayerData(profile, ping, mode, name));
        }
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeEnumValue(action);
        buf.writeVarInt(players.size());
        for (AddPlayerData player : players) {
            buf.writeUniqueId(player.getProfile().getId());
            switch (action) {
                case ADD_PLAYER -> {
                    buf.writeString(player.getProfile().getName());
                    buf.writeVarInt(player.getProfile().getProperties().size());
                    for (Property property : player.getProfile().getProperties().values()) {
                        buf.writeString(property.name());
                        buf.writeString(property.value());
                        buf.writeBoolean(property.hasSignature());
                        if (property.hasSignature()) buf.writeString(property.signature());
                    }
                    buf.writeVarInt(player.getGameMode().getID());
                    buf.writeVarInt(player.getPing());
                    writeName(buf, player);
                }
                case UPDATE_GAME_MODE -> buf.writeVarInt(player.getGameMode().getID());
                case UPDATE_LATENCY -> buf.writeVarInt(player.getPing());
                case UPDATE_DISPLAY_NAME -> writeName(buf, player);
                case REMOVE_PLAYER -> {}
            }
        }
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handlePlayerListItem(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        if (action == null || mcc$players.isEmpty()) return null;
        return switch (action) {
            case ADD_PLAYER -> net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(mcc$players);
            case REMOVE_PLAYER -> new net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket(
                    mcc$players.stream().map(net.minecraft.world.entity.Entity::getUUID).toList());
            case UPDATE_GAME_MODE -> new net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket(
                    java.util.EnumSet.of(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE), mcc$players);
            case UPDATE_LATENCY -> new net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket(
                    java.util.EnumSet.of(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY), mcc$players);
            case UPDATE_DISPLAY_NAME -> new net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket(
                    java.util.EnumSet.of(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), mcc$players);
        };
    }

    public enum Action {
        ADD_PLAYER, UPDATE_GAME_MODE, UPDATE_LATENCY, UPDATE_DISPLAY_NAME, REMOVE_PLAYER
    }

    public class AddPlayerData {
        private final int ping;
        private final GameType gamemode;
        private final GameProfile profile;
        private final ITextComponent displayName;

        public AddPlayerData(GameProfile profileIn, int latencyIn, GameType gameModeIn, ITextComponent displayNameIn) {
            this.profile = profileIn;
            this.ping = latencyIn;
            this.gamemode = gameModeIn;
            this.displayName = displayNameIn;
        }

        public GameProfile getProfile() {
            return profile;
        }

        public int getPing() {
            return ping;
        }

        public GameType getGameMode() {
            return gamemode;
        }

        public ITextComponent getDisplayName() {
            return displayName;
        }

        @Override
        public String toString() {
            return "AddPlayerData{latency=" + ping + ", gameMode=" + gamemode + ", profile=" + profile + ", displayName=" + displayName + "}";
        }
    }
}
