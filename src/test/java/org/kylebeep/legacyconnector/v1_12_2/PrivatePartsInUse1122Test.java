package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import java.lang.reflect.Method;
import java.util.EnumMap;
import legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkGeneratorFlat;
import legacyconnector.v1_12_2.net.minecraft.world.gen.FlatGeneratorInfo;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.FMLEmbeddedChannel;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.SimpleChannelHandlerWrapper;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.SimpleIndexedCodec;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/** Private parts of the game and of Forge that mods read by reflection and use at once: there has to be something in them. */
class PrivatePartsInUse1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A generator that copies the parts of the superflat one, as Just Enough Dimensions' does. */
    @Test
    void theSuperflatGeneratorsParts() {
        var flat = new ChunkGeneratorFlat(null, 1L, false, "3;minecraft:bedrock,2*minecraft:dirt,minecraft:grass;1;dungeon,lake,lava_lake");
        FlatGeneratorInfo info = ReflectionHelper.getPrivateValue(ChunkGeneratorFlat.class, flat, "flatWorldGenInfo");
        assertTrue(info.getWorldFeatures().containsKey("dungeon"));
        assertNotNull(ReflectionHelper.getPrivateValue(ChunkGeneratorFlat.class, flat, "waterLakeGenerator"));
        assertNotNull(ReflectionHelper.getPrivateValue(ChunkGeneratorFlat.class, flat, "lavaLakeGenerator"));
        assertEquals(true, ReflectionHelper.getPrivateValue(ChunkGeneratorFlat.class, flat, "hasDungeons"));
    }

    public static class Message implements IMessage {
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

    public static class OtherCodec extends SimpleIndexedCodec {
    }

    /** What Pixelmon's wrapper does in its constructor and with each message. */
    static class OwnWrapper extends SimpleNetworkWrapper {
        final EnumMap<Side, FMLEmbeddedChannel> channels;
        final OtherCodec codec = new OtherCodec();

        OwnWrapper(String name) {
            super(name);
            SimpleIndexedCodec old = ReflectionHelper.getPrivateValue(SimpleNetworkWrapper.class, this, "packetCodec");
            channels = ReflectionHelper.getPrivateValue(SimpleNetworkWrapper.class, this, "channels");
            for (Side side : Side.values()) channels.get(side).pipeline().replace(old, "BetterIndexedCodec#0", codec);
            ReflectionHelper.setPrivateValue(SimpleNetworkWrapper.class, this, codec, "packetCodec");
        }

        void add(IMessageHandler<Message, IMessage> handler, int number, Side side) throws Exception {
            codec.addDiscriminator(number, Message.class);
            FMLEmbeddedChannel channel = channels.get(side);
            var wrapper = new SimpleChannelHandlerWrapper<Message, IMessage>(handler, side, Message.class);
            Class<?> type = ReflectionHelper.getPrivateValue(SimpleNetworkWrapper.class, null, "defaultChannelPipeline");
            Method generate = ReflectionHelper.getPrivateValue(SimpleNetworkWrapper.class, null, "generateName");
            ChannelPipeline pipeline = channel.pipeline();
            String name = (String) ReflectionCompat.invoke(generate, type.cast(pipeline), (ChannelHandler) wrapper);
            pipeline.addAfter(channel.findChannelHandlerNameForType(OtherCodec.class), name, wrapper);
        }
    }

    @Test
    void aWrapperBuiltOnForgesPipelines() throws Exception {
        var wrapper = new OwnWrapper("privatepartstest");
        int[] got = new int[1];
        wrapper.add((message, context) -> {
            got[0] = message.number;
            return null;
        }, 3, Side.CLIENT);
        var message = new Message();
        message.number = 1710;
        var packet = (FMLProxyPacket) (Object) wrapper.getPacketFrom(message);
        assertEquals(3, packet.payload().getByte(0));
        wrapper.channels.get(Side.CLIENT).writeInbound(packet);
        assertEquals(1710, got[0]);
        assertSame(wrapper.codec, ReflectionHelper.getPrivateValue(SimpleNetworkWrapper.class, wrapper, "packetCodec"));
    }

    /** No class of its own: the mod puts a type into Forge's codec and a handler into the pipeline, and sends by the wrapper. */
    @Test
    void aTypePutIntoForgesCodec() {
        var wrapper = new SimpleNetworkWrapper("privatepartscodec");
        int[] got = new int[1];
        EnumMap<Side, FMLEmbeddedChannel> channels = ReflectionHelper.getPrivateValue(SimpleNetworkWrapper.class, wrapper, "channels");
        FMLEmbeddedChannel client = channels.get(Side.CLIENT);
        IMessageHandler<Message, IMessage> handler = (message, context) -> {
            got[0] = message.number;
            return null;
        };
        client.pipeline().addAfter(client.findChannelHandlerNameForType(SimpleIndexedCodec.class), "own", new SimpleChannelHandlerWrapper<Message, IMessage>(handler, Side.CLIENT, Message.class));
        SimpleIndexedCodec codec = ReflectionHelper.getPrivateValue(SimpleNetworkWrapper.class, wrapper, "packetCodec");
        codec.addDiscriminator(4, Message.class);
        var message = new Message();
        message.number = 919;
        var packet = (FMLProxyPacket) (Object) wrapper.getPacketFrom(message);
        assertEquals(4, packet.payload().getByte(0));
        client.writeInbound(packet);
        assertEquals(919, got[0]);
    }
}
