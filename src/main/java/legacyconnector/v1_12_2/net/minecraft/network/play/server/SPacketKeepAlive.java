package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/** The server asks whether the client is still there; the client answers with the same number. */
public class SPacketKeepAlive implements Packet<INetHandlerPlayClient> {
    private long id;

    public SPacketKeepAlive() {
    }

    public SPacketKeepAlive(long idIn) {
        this.id = idIn;
    }

    /** 1.8 to 1.11: the number was an int. */
    public SPacketKeepAlive(int idIn) {
        this((long) idIn);
    }

    public long getId() {
        return id;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        id = buf.readLong();
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeLong(id);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        return new net.minecraft.network.protocol.common.ClientboundKeepAlivePacket(id);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleKeepAlive(this);
    }
}
