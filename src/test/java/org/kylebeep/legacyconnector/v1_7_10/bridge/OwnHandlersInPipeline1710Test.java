package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLEmbeddedChannel;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkRegistry;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLProxyPacket;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessage;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.MessageContext;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.SimpleChannelHandlerWrapper;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.SimpleIndexedCodec;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.ReflectionHelper;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * FML's message wrapper keeps its codec and its two pipelines in private fields, and a mod may put its message types and one handler for all of them there itself
 * (#919: GregTech 4's machine windows and sounds had no channel).
 */
class OwnHandlersInPipeline1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public abstract static class Base implements IMessage {
        int number;

        @Override
        public void fromBytes(ByteBuf buf) {
            number = buf.readInt();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(number);
        }
    }

    public static class Window extends Base {}

    public static class Sound extends Base {}

    /** No {@link Base}: the mod's one handler stands in front of the registered ones and would take it, as in FML's pipeline. */
    public static class Registered implements IMessage {
        int number;

        @Override
        public void fromBytes(ByteBuf buf) {
            number = buf.readInt();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(number);
        }
    }

    private static <M extends Base> M message(M made, int number) {
        made.number = number;
        return made;
    }

    private static Registered registered(int number) {
        var made = new Registered();
        made.number = number;
        return made;
    }

    private static final class All implements IMessageHandler<Base, IMessage> {
        final List<Base> got = new ArrayList<>();
        Side side;

        @Override
        public IMessage onMessage(Base message, MessageContext ctx) {
            got.add(message);
            side = ctx.side;
            return null;
        }
    }

    /** What the mod does as it loads. */
    private static void enter(SimpleNetworkWrapper wrapper, All handler) {
        EnumMap<Side, FMLEmbeddedChannel> channels = ReflectionHelper.getPrivateValue(SimpleNetworkWrapper.class, wrapper, "channels");
        FMLEmbeddedChannel client = channels.get(Side.CLIENT);
        client.pipeline().addAfter(client.findChannelHandlerNameForType(SimpleIndexedCodec.class), "AllOfThem",
                new SimpleChannelHandlerWrapper<Base, IMessage>(handler, Side.CLIENT, Base.class));
        SimpleIndexedCodec codec = ReflectionHelper.getPrivateValue(SimpleNetworkWrapper.class, wrapper, "packetCodec");
        codec.addDiscriminator(0, Window.class);
        codec.addDiscriminator(1, Sound.class);
    }

    @Test
    void typesAndOneHandlerPutInByTheModArrive() {
        var wrapper = NetworkRegistry.INSTANCE.newSimpleChannel("ownhandlers");
        var handler = new All();
        enter(wrapper, handler);

        var packet = assertInstanceOf(FMLProxyPacket.class, wrapper.getPacketFrom(message(new Sound(), 919)));
        assertEquals("ownhandlers", packet.channel());
        byte[] data = packet.mcc$bytes();
        assertEquals(1 + 4, data.length, "the number of the type, then the message's own bytes");
        assertEquals(1, data[0]);
        assertNull(NetworkBridge.simple("ownhandlers", data), "the other end finds the type in its pipeline, not among registered messages");

        FmlChannelBridge.deliver("ownhandlers", data, Side.CLIENT, null);
        assertEquals(1, handler.got.size());
        assertEquals(919, assertInstanceOf(Sound.class, handler.got.get(0)).number);
        assertSame(Side.CLIENT, handler.side);
    }

    @Test
    void aRegisteredMessageKeepsItsWay() {
        var wrapper = NetworkRegistry.INSTANCE.newSimpleChannel("ownandregistered");
        var registered = new ArrayList<Integer>();
        IMessageHandler<Registered, IMessage> own = (message, ctx) -> {
            registered.add(message.number);
            return null;
        };
        wrapper.registerMessage(own, Registered.class, 7, Side.CLIENT);
        enter(wrapper, new All());

        var packet = wrapper.getPacketFrom(registered(5));
        assertFalse(packet instanceof FMLProxyPacket);
        var payload = SimpleNetworkWrapper.mcc$payloadOf(packet);
        assertNotNull(payload);
        NetworkBridge.deliverToClient("ownandregistered", payload.discriminator(), payload.data());
        assertEquals(List.of(5), registered);

        // the same message written by hand into the pipeline goes as the registered one too, and the pipeline knows it
        byte[] data = {7, 0, 0, 0, 6};
        assertNotNull(NetworkBridge.simple("ownandregistered", data));
        FmlChannelBridge.deliver("ownandregistered", data, Side.CLIENT, null);
        assertEquals(List.of(5, 6), registered);
    }

    /** A codec of the mod's own, which writes more than FML's. */
    private static final class Doubled extends SimpleIndexedCodec {
        @Override
        public void encodeInto(ChannelHandlerContext ctx, IMessage msg, ByteBuf target) throws Exception {
            super.encodeInto(ctx, msg, target);
            super.encodeInto(ctx, msg, target);
        }
    }

    private static final class OwnWrapper extends SimpleNetworkWrapper {
        OwnWrapper(String name) {
            super(name);
            SimpleIndexedCodec old = ReflectionHelper.getPrivateValue(SimpleNetworkWrapper.class, this, "packetCodec");
            EnumMap<Side, FMLEmbeddedChannel> channels = ReflectionHelper.getPrivateValue(SimpleNetworkWrapper.class, this, "channels");
            var codec = new Doubled();
            for (Side side : Side.values()) channels.get(side).pipeline().replace(old, "doubled", codec);
            ReflectionHelper.setPrivateValue(SimpleNetworkWrapper.class, this, codec, "packetCodec");
        }
    }

    @Test
    void aSubclassWithItsOwnCodecWritesWithIt() {
        var wrapper = new OwnWrapper("owncodec");
        IMessageHandler<Registered, IMessage> none = (message, ctx) -> null;
        wrapper.registerMessage(none, Registered.class, 2, Side.SERVER);
        var packet = assertInstanceOf(FMLProxyPacket.class, wrapper.getPacketFrom(registered(3)));
        assertEquals(1 + 2 * 4, packet.mcc$bytes().length);
        assertNull(NetworkBridge.simple("owncodec", packet.mcc$bytes()));
    }
}
