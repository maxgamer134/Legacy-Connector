package legacyconnector.v1_12_2.net.minecraft.network.handshake.client;

import legacyconnector.v1_12_2.net.minecraft.network.EnumConnectionState;
import legacyconnector.v1_12_2.net.minecraft.network.INetHandler;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;

/**
 * The first packet of a connection: the address the client dialled and the state it asks for. Sent on a connection a mod opened
 * ({@code NetworkManager.createNetworkManagerAndConnect}), it starts the modern handshake into that state ({@code NetworkManager.sendPacket}).
 */
public class C00Handshake implements Packet<INetHandler> {
    private int protocolVersion;
    private String ip;
    private int port;
    private EnumConnectionState requestedState;
    private boolean hasFMLMarker;

    public C00Handshake() {
    }

    public C00Handshake(String address, int port, EnumConnectionState state) {
        this(address, port, state, false);
    }

    public C00Handshake(String address, int port, EnumConnectionState state, boolean addFMLMarker) {
        this.protocolVersion = 340;
        this.ip = address;
        this.port = port;
        this.requestedState = state;
        this.hasFMLMarker = addFMLMarker;
    }

    @Override
    public void readPacketData(PacketBuffer buf) {
        protocolVersion = buf.readVarInt();
        ip = buf.readString(255);
        port = buf.readUnsignedShort();
        requestedState = EnumConnectionState.getById(buf.readVarInt());
        hasFMLMarker = ip.contains("\0FML\0");
        ip = ip.split("\0")[0];
    }

    @Override
    public void writePacketData(PacketBuffer buf) {
        buf.writeVarInt(protocolVersion);
        buf.writeString(ip + "\0FML\0");
        buf.writeShort(port);
        buf.writeVarInt(requestedState.getId());
    }

    @Override
    public void processPacket(INetHandler handler) {
    }

    public EnumConnectionState getRequestedState() {
        return requestedState;
    }

    public int getProtocolVersion() {
        return protocolVersion;
    }

    public boolean hasFMLMarker() {
        return hasFMLMarker;
    }

    public String mcc$ip() {
        return ip;
    }

    public int mcc$port() {
        return port;
    }
}
