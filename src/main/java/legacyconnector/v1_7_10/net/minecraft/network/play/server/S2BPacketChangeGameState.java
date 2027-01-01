package legacyconnector.v1_7_10.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;

/** Game state change: weather, game mode, credits, arrow hit sound. */
public class S2BPacketChangeGameState extends Packet {
    public static final String[] MESSAGE_NAMES = {"tile.bed.notValid", null, null, "gameMode.changed"};

    private int state;
    private float value;

    public S2BPacketChangeGameState() {
    }

    public S2BPacketChangeGameState(int state, float value) {
        this.state = state;
        this.value = value;
    }

    @Override
    public void readPacketData(PacketBuffer data) throws IOException {
        state = data.readUnsignedByte();
        value = data.readFloat();
    }

    @Override
    public void writePacketData(PacketBuffer data) throws IOException {
        data.writeByte(state);
        data.writeFloat(value);
    }

    public int func_149138_c() {
        return state;
    }

    public float func_149137_d() {
        return value;
    }

    @Override
    public void mcc$send(net.minecraft.server.level.ServerPlayer player) {
        ClientboundGameEventPacket.Type type = switch (state) {
            case 0 -> ClientboundGameEventPacket.NO_RESPAWN_BLOCK_AVAILABLE;
            case 1 -> ClientboundGameEventPacket.START_RAINING;
            case 2 -> ClientboundGameEventPacket.STOP_RAINING;
            case 3 -> ClientboundGameEventPacket.CHANGE_GAME_MODE;
            case 4 -> ClientboundGameEventPacket.WIN_GAME;
            case 5 -> ClientboundGameEventPacket.DEMO_EVENT;
            case 6 -> ClientboundGameEventPacket.ARROW_HIT_PLAYER;
            case 7 -> ClientboundGameEventPacket.RAIN_LEVEL_CHANGE;
            case 8 -> ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE;
            default -> null;
        };
        if (type != null) player.connection.send(new ClientboundGameEventPacket(type, value));
    }
}
