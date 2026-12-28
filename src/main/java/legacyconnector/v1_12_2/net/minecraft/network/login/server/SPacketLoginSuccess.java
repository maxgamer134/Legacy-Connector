package legacyconnector.v1_12_2.net.minecraft.network.login.server;

import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.login.INetHandlerLoginClient;

/** The login is done: the player's profile. */
public class SPacketLoginSuccess implements Packet<INetHandlerLoginClient> {
    private GameProfile profile;

    public SPacketLoginSuccess() {
    }

    public SPacketLoginSuccess(GameProfile profileIn) {
        this.profile = profileIn;
    }

    public GameProfile getProfile() {
        return profile;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        String id = buf.readString(36);
        String name = buf.readString(16);
        // a modern profile refuses to have no id: the nil id stands for it
        profile = new GameProfile(id.isEmpty() ? net.minecraft.util.Util.NIL_UUID : UUID.fromString(id), name);
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        UUID id = profile.getId();
        buf.writeString(id == null || id.equals(net.minecraft.util.Util.NIL_UUID) ? "" : id.toString());
        buf.writeString(profile.getName());
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        return profile == null ? null : new net.minecraft.network.protocol.login.ClientboundGameProfilePacket(profile, true);
    }

    @Override
    public void processPacket(INetHandlerLoginClient handler) {
        handler.handleLoginSuccess(this);
    }
}
