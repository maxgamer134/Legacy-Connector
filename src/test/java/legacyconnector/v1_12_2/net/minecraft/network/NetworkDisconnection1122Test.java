package legacyconnector.v1_12_2.net.minecraft.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayServer;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.network.Connection;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * 1.12.2's {@code NetworkManager.handleDisconnection}: once the channel is closed, the handler hears of it once, with the exit message or else
 * "multiplayer.disconnect.generic".
 */
class NetworkDisconnection1122Test {
    @Test
    void theHandlerOfTheManagerIsToldOnce() throws Exception {
        GameForTests.boot();
        var manager = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        var closed = new EmbeddedChannel();
        closed.close().syncUninterruptibly();
        var channel = Connection.class.getDeclaredField("channel");
        channel.setAccessible(true);
        channel.set(manager.mcc$modern(), closed);
        var told = new ArrayList<ITextComponent>();
        manager.setNetHandler(new INetHandlerPlayServer() {
            @Override
            public void onDisconnect(ITextComponent reason) {
                told.add(reason);
            }
        });

        manager.handleDisconnection();
        manager.handleDisconnection();

        assertEquals(1, told.size());
        var reason = assertInstanceOf(TextComponentTranslation.class, told.get(0));
        assertEquals("multiplayer.disconnect.generic", reason.getKey());
    }
}
