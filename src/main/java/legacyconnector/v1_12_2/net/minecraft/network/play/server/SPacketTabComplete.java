package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/** The completions the server offers for a half-typed chat command. */
public class SPacketTabComplete implements Packet<INetHandlerPlayClient> {
    private String[] matches;

    public SPacketTabComplete() {
    }

    public SPacketTabComplete(String[] matchesIn) {
        this.matches = matchesIn;
    }

    public String[] getMatches() {
        return matches;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        matches = new String[buf.readVarInt()];
        for (int i = 0; i < matches.length; i++) matches[i] = buf.readString(32767);
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeVarInt(matches.length);
        for (String match : matches) buf.writeString(match);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleTabComplete(this);
    }
}
