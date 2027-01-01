package legacyconnector.v1_7_10.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;

/** Experience bar progress, total points and level. */
public class S1FPacketSetExperience extends Packet {
    private float progress;
    private int total;
    private int level;

    public S1FPacketSetExperience() {
    }

    public S1FPacketSetExperience(float progress, int total, int level) {
        this.progress = progress;
        this.total = total;
        this.level = level;
    }

    @Override
    public void readPacketData(PacketBuffer data) throws IOException {
        progress = data.readFloat();
        level = data.readShort();
        total = data.readShort();
    }

    @Override
    public void writePacketData(PacketBuffer data) throws IOException {
        data.writeFloat(progress);
        data.writeShort(level);
        data.writeShort(total);
    }

    public float func_149397_c() {
        return progress;
    }

    public int func_149396_d() {
        return total;
    }

    public int func_149395_e() {
        return level;
    }

    @Override
    public void mcc$send(net.minecraft.server.level.ServerPlayer player) {
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetExperiencePacket(progress, total, level));
    }
}
