package legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl;

import io.netty.channel.ChannelFutureListener;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLEmbeddedChannel;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLOutboundHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkRegistry;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import org.kylebeep.legacyconnector.v1_7_10.bridge.NetworkBridge;

/**
 * Legacy message mcc$channel. All legacy channels share one modern payload type ({@code legacyconnector:legacy}) that carries
 * the channel name, discriminator and the bytes written by {@link IMessage#toBytes}.
 */
public class SimpleNetworkWrapper {
    // ---- FML's own two fields, private there and read by name. A mod that puts its message types into the codec and its handlers into the pipelines itself
    // (GregTech 4), or a subclass with another codec, sends those messages through the pipelines; what registerMessage was told goes the short way.
    private EnumMap<Side, FMLEmbeddedChannel> channels;
    private SimpleIndexedCodec packetCodec;

    private final NetworkBridge.Channel mcc$channel;
    private final String mcc$name;
    /** The codec the pipelines are made with, whatever a mod puts into {@link #packetCodec} later. */
    private final SimpleIndexedCodec mcc$codec;
    private final List<Registered> mcc$registered = new ArrayList<>();
    private volatile boolean mcc$made;

    private record Registered(IMessageHandler<?, ?> handler, Class<? extends IMessage> type, Side side) {}

    public SimpleNetworkWrapper(String channelName) {
        this.mcc$name = channelName;
        this.mcc$channel = NetworkBridge.channel(channelName);
        this.packetCodec = this.mcc$codec = new SimpleIndexedCodec();
        this.channels = new Pipelines();
        this.mcc$channel.pipelines = this.channels;
    }

    private synchronized void mcc$pipelines(Pipelines into) {
        if (mcc$made) return;
        mcc$made = true;
        if (getClass() != SimpleNetworkWrapper.class) mcc$channel.ownCodec = true;
        mcc$channel.piped = true;
        NetworkRegistry.INSTANCE.newChannel(mcc$name, mcc$codec).forEach(into::put);
        for (Registered r : mcc$registered) mcc$pipe(into, r);
    }

    /** The pipelines of both sides, made when someone first looks into them: most mods never do. */
    @SuppressWarnings("serial")
    private final class Pipelines extends EnumMap<Side, FMLEmbeddedChannel> {
        Pipelines() {
            super(Side.class);
        }

        @Override
        public FMLEmbeddedChannel get(Object side) {
            mcc$pipelines(this);
            return super.get(side);
        }

        @Override
        public boolean containsKey(Object side) {
            mcc$pipelines(this);
            return super.containsKey(side);
        }

        @Override
        public int size() {
            mcc$pipelines(this);
            return super.size();
        }

        @Override
        public Set<Side> keySet() {
            mcc$pipelines(this);
            return super.keySet();
        }

        @Override
        public Collection<FMLEmbeddedChannel> values() {
            mcc$pipelines(this);
            return super.values();
        }

        @Override
        public Set<Map.Entry<Side, FMLEmbeddedChannel>> entrySet() {
            mcc$pipelines(this);
            return super.entrySet();
        }
    }

    /** As FML added a handler: right after the codec, under the name of its class; a class that is there already gets a name of netty's. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void mcc$pipe(EnumMap<Side, FMLEmbeddedChannel> channels, Registered r) {
        FMLEmbeddedChannel channel = channels.get(r.side());
        String name = r.handler().getClass().getName();
        channel.pipeline().addAfter(channel.findChannelHandlerNameForType(SimpleIndexedCodec.class), channel.pipeline().get(name) == null ? name : null,
                new SimpleChannelHandlerWrapper((IMessageHandler) r.handler(), r.side(), r.type()));
    }

    /** Whether this message goes through the pipelines. Someone who only looked at them changes nothing for the messages registered here. */
    private boolean mcc$piped(IMessage message) {
        return mcc$made && (getClass() != SimpleNetworkWrapper.class || !mcc$channel.knows(message.getClass()));
    }

    private void mcc$write(Side from, FMLOutboundHandler.OutboundTarget target, Object args, IMessage message) {
        FMLEmbeddedChannel out = channels.get(from);
        out.attr(FMLOutboundHandler.FML_MESSAGETARGET).set(target);
        if (args != null) out.attr(FMLOutboundHandler.FML_MESSAGETARGETARGS).set(args);
        out.writeAndFlush(message).addListener(ChannelFutureListener.FIRE_EXCEPTION_ON_FAILURE);
    }

    public <REQ extends IMessage, REPLY extends IMessage> void registerMessage(Class<? extends IMessageHandler<REQ, REPLY>> handlerClass,
                                                                               Class<REQ> messageType, int discriminator, Side side) {
        try {
            var ctor = handlerClass.getDeclaredConstructor();
            ctor.setAccessible(true);
            registerMessage(ctor.newInstance(), messageType, discriminator, side);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Cannot instantiate message handler " + handlerClass.getName(), e);
        }
    }

    public <REQ extends IMessage, REPLY extends IMessage> void registerMessage(IMessageHandler<? super REQ, ? extends REPLY> handler,
                                                                               Class<REQ> messageType, int discriminator, Side side) {
        mcc$channel.register(discriminator, messageType, handler, side);
        packetCodec.addDiscriminator(discriminator, messageType);
        synchronized (this) {
            Registered r = new Registered(handler, messageType, side);
            mcc$registered.add(r);
            if (mcc$made) mcc$pipe(channels, r);
        }
    }

    public void sendToAll(IMessage message) {
        if (mcc$piped(message)) mcc$write(Side.SERVER, FMLOutboundHandler.OutboundTarget.ALL, null, message);
        else mcc$channel.sendToAll(message);
    }

    public void sendTo(IMessage message, EntityPlayerMP player) {
        if (mcc$piped(message)) mcc$write(Side.SERVER, FMLOutboundHandler.OutboundTarget.PLAYER, player, message);
        else mcc$channel.sendTo(message, player.mcc$serverPlayer());
    }

    public void sendToAllAround(IMessage message, NetworkRegistry.TargetPoint point) {
        if (mcc$piped(message)) mcc$write(Side.SERVER, FMLOutboundHandler.OutboundTarget.ALLAROUNDPOINT, point, message);
        else mcc$channel.sendToAllAround(message, point.dimension, point.x, point.y, point.z, point.range);
    }

    public void sendToDimension(IMessage message, int dimensionId) {
        if (mcc$piped(message)) mcc$write(Side.SERVER, FMLOutboundHandler.OutboundTarget.DIMENSION, dimensionId, message);
        else mcc$channel.sendToDimension(message, dimensionId);
    }

    public void sendToServer(IMessage message) {
        if (mcc$piped(message)) mcc$write(Side.CLIENT, FMLOutboundHandler.OutboundTarget.TOSERVER, null, message);
        else mcc$channel.sendToServer(message);
    }

    /** The message as a packet, for mods that send it through a vanilla path themselves (to a player's connection, chunk watchers). */
    public legacyconnector.v1_7_10.net.minecraft.network.Packet getPacketFrom(IMessage message) {
        if (mcc$piped(message)) return channels.get(Side.SERVER).generatePacketFrom(message);
        return new MessagePacket(mcc$channel.payload(message));
    }

    /** The channel payload of a packet {@link #getPacketFrom} made, or null for any other packet (tile descriptions carry it to the client). */
    public static org.kylebeep.legacyconnector.core.network.LegacyPayload mcc$payloadOf(legacyconnector.v1_7_10.net.minecraft.network.Packet packet) {
        return packet instanceof MessagePacket message ? message.payload : null;
    }

    /** A channel message wrapped as a packet: delivered to a player or the server as the channel's payload. */
    private static final class MessagePacket extends legacyconnector.v1_7_10.net.minecraft.network.Packet {
        private final org.kylebeep.legacyconnector.core.network.LegacyPayload payload;

        MessagePacket(org.kylebeep.legacyconnector.core.network.LegacyPayload payload) {
            this.payload = payload;
        }

        @Override
        public void mcc$send(net.minecraft.server.level.ServerPlayer player) {
            org.kylebeep.legacyconnector.core.network.LegacyServerSends.toPlayer(player, payload);
        }

        @Override
        public void mcc$sendToServer() {
            org.kylebeep.legacyconnector.core.network.LegacyClientPayloads.send(payload);
        }
    }
}
