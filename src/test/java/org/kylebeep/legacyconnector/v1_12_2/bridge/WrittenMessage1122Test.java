package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.network.INetHandler;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.FMLEmbeddedChannel;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.FMLOutboundHandler;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;

/** Open Terrain Generator (#344) takes the map of pipelines out of its SimpleNetworkWrapper and writes a message to a connection's dispatcher. */
class WrittenMessage1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class Dimensions implements IMessage {
        int count;

        @Override
        public void fromBytes(ByteBuf buf) {
            count = buf.readInt();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(count);
        }
    }

    public static class Handler implements IMessageHandler<Dimensions, IMessage> {
        @Override
        public IMessage onMessage(Dimensions message, MessageContext context) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static EnumMap<Side, FMLEmbeddedChannel> pipelines(SimpleNetworkWrapper wrapper) throws ReflectiveOperationException {
        for (var field : SimpleNetworkWrapper.class.getDeclaredFields()) { // as the mod looks for it
            if (!field.getType().equals(EnumMap.class)) continue;
            field.setAccessible(true);
            return (EnumMap<Side, FMLEmbeddedChannel>) field.get(wrapper);
        }
        return null;
    }

    @Test
    void aMessageWrittenToAConnectionIsSentThere() throws ReflectiveOperationException {
        var wrapper = new SimpleNetworkWrapper("written1122");
        wrapper.registerMessage(new Handler(), Dimensions.class, 3, Side.CLIENT);
        var pipelines = pipelines(wrapper);
        assertNotNull(pipelines);
        List<LegacyPayload> sent = new ArrayList<>();
        var dispatcher = new NetworkDispatcher((INetHandler) null, Side.SERVER) {
            @Override
            public void mcc$send(LegacyPayload payload) {
                sent.add(payload);
            }
        };
        var server = pipelines.get(Side.SERVER);
        server.attr(FMLOutboundHandler.FML_MESSAGETARGET).set(FMLOutboundHandler.OutboundTarget.DISPATCHER);
        server.attr(FMLOutboundHandler.FML_MESSAGETARGETARGS).set(dispatcher);
        var message = new Dimensions();
        message.count = 7;
        server.writeOutbound(message);

        assertEquals(1, sent.size());
        assertEquals("written1122", sent.get(0).channel());
        assertEquals(3, sent.get(0).discriminator());
        assertEquals(7, java.nio.ByteBuffer.wrap(sent.get(0).data()).getInt());
    }

    @Test
    void withoutATargetItIsAPacket() throws ReflectiveOperationException {
        var wrapper = new SimpleNetworkWrapper("written1122b");
        wrapper.registerMessage(new Handler(), Dimensions.class, 0, Side.CLIENT);
        assertNotNull(pipelines(wrapper).get(Side.SERVER).generatePacketFrom(new Dimensions()));
    }

    /** The channel FML's list says is there can be had from it, and it is the wrapper's own. */
    @Test
    void aMessageChannelIsInTheList() throws ReflectiveOperationException {
        var registry = legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.NetworkRegistry.INSTANCE;
        var wrapper = new SimpleNetworkWrapper("written1122c");
        for (Side side : Side.values()) {
            org.junit.jupiter.api.Assertions.assertTrue(registry.hasChannel("written1122c", side));
            var listed = registry.getChannel("written1122c", side);
            assertNotNull(listed);
            org.junit.jupiter.api.Assertions.assertSame(pipelines(wrapper).get(side), listed);
            org.junit.jupiter.api.Assertions.assertNull(registry.getChannel("written1122-none", side));
        }
    }
}
