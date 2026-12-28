package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLOutboundHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLProxyPacket;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessage;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.MessageContext;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * Forge 1.7.10's TOSERVER target had no one to send to while the client was in no world, and the packet went nowhere (FMLOutboundHandler returned an
 * empty list). Mods rely on it: a key or tick handler that reports its state runs in the main menu too.
 */
class SendWithoutServer1710Test {
    public static class KeyState implements IMessage {
        @Override
        public void fromBytes(ByteBuf data) {}

        @Override
        public void toBytes(ByteBuf data) {
            data.writeBoolean(true);
        }
    }

    public static class Handler implements IMessageHandler<KeyState, IMessage> {
        @Override
        public IMessage onMessage(KeyState message, MessageContext context) {
            return null;
        }
    }

    private static net.neoforged.api.distmarker.Dist before;

    /** Only a client sends to a server; an earlier test can have left the other side, or none. */
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        before = net.neoforged.fml.loading.FMLEnvironment.getDist();
        side(net.neoforged.api.distmarker.Dist.CLIENT);
    }

    @AfterAll
    static void restore() throws ReflectiveOperationException {
        side(before);
    }

    @SuppressWarnings("removal")
    private static void side(net.neoforged.api.distmarker.Dist dist) throws ReflectiveOperationException {
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) f.get(null);
        var field = net.neoforged.fml.loading.FMLEnvironment.class.getDeclaredField("dist");
        unsafe.putObjectVolatile(unsafe.staticFieldBase(field), unsafe.staticFieldOffset(field), dist);
    }

    @Test
    void aPacketToNoServerGoesNowhere() {
        var channel = new SimpleNetworkWrapper("sendwithoutserver");
        channel.registerMessage(Handler.class, KeyState.class, 0, Side.SERVER);
        assertDoesNotThrow(() -> channel.sendToServer(new KeyState()));
        assertDoesNotThrow(() -> channel.getPacketFrom(new KeyState()).mcc$sendToServer());
        assertDoesNotThrow(() -> FmlChannelBridge.send(new FMLProxyPacket(Unpooled.buffer().writeByte(1), "sendwithoutserver"),
                FMLOutboundHandler.OutboundTarget.TOSERVER, null));
    }
}
