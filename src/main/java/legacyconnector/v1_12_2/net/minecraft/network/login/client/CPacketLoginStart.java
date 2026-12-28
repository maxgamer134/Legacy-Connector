package legacyconnector.v1_12_2.net.minecraft.network.login.client;

import com.mojang.authlib.GameProfile;
import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.login.INetHandlerLoginServer;

/** The client's first login packet: the player's name. */
public class CPacketLoginStart implements Packet<INetHandlerLoginServer> {
    private GameProfile profile;

    public CPacketLoginStart() {
    }

    public CPacketLoginStart(GameProfile profileIn) {
        this.profile = profileIn;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        // 1.12.2 leaves the id null (only the name is sent); a modern profile refuses that: the nil id stands for "not known yet"
        profile = new GameProfile(net.minecraft.util.Util.NIL_UUID, buf.readString(16));
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeString(profile.getName());
    }

    @Override
    public void processPacket(INetHandlerLoginServer handler) {
        handler.processLoginStart(this);
    }

    public GameProfile getProfile() {
        return profile;
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        return profile == null ? null : new net.minecraft.network.protocol.login.ServerboundHelloPacket(profile.getName(), profile.getId());
    }
}
