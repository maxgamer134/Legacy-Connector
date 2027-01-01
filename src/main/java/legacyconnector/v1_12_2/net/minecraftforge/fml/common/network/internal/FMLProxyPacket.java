package legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import legacyconnector.v1_12_2.net.minecraft.network.INetHandler;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;

/**
 * The raw payload of a mod channel: its name and bytes. Packets that arrived carry the handler of their connection
 * ({@link #handler()}); sent ones travel as the layer's modern payload ({@link #mcc$modern}).
 */
public class FMLProxyPacket implements Packet<INetHandler> {
    private final String channel;
    private Side target;
    private final PacketBuffer payload;
    private INetHandler netHandler;
    private legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.handshake.NetworkDispatcher dispatcher;

    public FMLProxyPacket(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload original) {
        this(original.getBufferData(), original.getChannelName());
        this.target = Side.CLIENT;
    }

    public FMLProxyPacket(legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketCustomPayload original) {
        this(original.getBufferData(), original.getChannelName());
        this.target = Side.SERVER;
    }

    public FMLProxyPacket(PacketBuffer payload, String channel) {
        this.channel = channel;
        this.payload = payload;
    }

    public FMLProxyPacket(ByteBuf payload, String channel) {
        this(payload instanceof PacketBuffer pb ? pb : new PacketBuffer(payload), channel);
    }

    @Override
    public void readPacketData(PacketBuffer buf) {
        throw new UnsupportedOperationException("FMLProxyPacket is not read from a buffer");
    }

    @Override
    public void writePacketData(PacketBuffer buf) {
        buf.writeBytes(payload.duplicate());
    }

    @Override
    public void processPacket(INetHandler handler) {
        org.kylebeep.legacyconnector.v1_12_2.bridge.FmlChannelBridge1122.deliver(channel, mcc$bytes(),
                handler instanceof legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayServer ? Side.SERVER : Side.CLIENT, handler);
    }

    public String channel() {
        return channel;
    }

    public ByteBuf payload() {
        return payload;
    }

    public INetHandler handler() {
        return netHandler;
    }

    public void mcc$setHandler(INetHandler handler) {
        this.netHandler = handler;
    }

    public void setTarget(Side target) {
        this.target = target;
    }

    public Side getTarget() {
        return target;
    }

    /** The connection the packet arrived on (see {@code NetworkDispatcher}); null for packets made to be sent. */
    public legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.handshake.NetworkDispatcher getDispatcher() {
        return dispatcher;
    }

    public void setDispatcher(legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.handshake.NetworkDispatcher networkDispatcher) {
        this.dispatcher = networkDispatcher;
    }

    public Object mcc$dispatcher() {
        return dispatcher;
    }

    public byte[] mcc$bytes() {
        ByteBuf copy = payload.duplicate();
        byte[] data = new byte[copy.readableBytes()];
        copy.readBytes(data);
        return data;
    }

    public FMLProxyPacket copy() {
        FMLProxyPacket p = new FMLProxyPacket(Unpooled.wrappedBuffer(mcc$bytes()), channel);
        p.target = target;
        p.netHandler = netHandler;
        p.dispatcher = dispatcher;
        return p;
    }

    /** Sent from the server to a client (the payload direction a vanilla connection carries it in). */
    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        var p = org.kylebeep.legacyconnector.v1_12_2.bridge.FmlChannelBridge1122.payload(this);
        return target == Side.SERVER ? new net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket(p)
                : new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(p);
    }

    /** The packet a client sends it in. */
    public Packet<legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayServer> toC17Packet() {
        return new legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketCustomPayload(channel, payload);
    }

    private static final int PART_SIZE = 0x100000 - 0x50;

    /** The packets a server sends it in: one, or for a large one the "FML|MP" head (channel, parts, bytes) and its numbered parts. */
    public java.util.List<Packet<legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient>> toS3FPackets() throws java.io.IOException {
        java.util.List<Packet<legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient>> out = new java.util.ArrayList<>();
        byte[] data = payload.array();
        if (data.length < PART_SIZE) {
            out.add(new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload(channel, new PacketBuffer(payload.duplicate())));
            return out;
        }
        int parts = (int) Math.ceil(data.length / (double) (PART_SIZE - 1));
        if (parts > 255) throw new IllegalArgumentException("Payload may not be larger than 267366480 bytes");
        PacketBuffer head = new PacketBuffer(Unpooled.buffer());
        head.writeString(channel);
        head.writeByte(parts);
        head.writeInt(data.length);
        out.add(new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload("FML|MP", head));
        int offset = 0;
        for (int x = 0; x < parts; x++) {
            byte[] part = new byte[Math.min(PART_SIZE, data.length - offset + 1)];
            part[0] = (byte) (x & 0xFF);
            System.arraycopy(data, offset, part, 1, part.length - 1);
            offset += part.length - 1;
            out.add(new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload("FML|MP", new PacketBuffer(Unpooled.wrappedBuffer(part))));
        }
        return out;
    }
}
