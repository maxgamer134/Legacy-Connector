package legacyconnector.v1_12_2.net.minecraft.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * The anti-cheat fields of 1.12.2's play handler, which mods write to keep a player from being kicked, and {@code update()}, which ticks the
 * handler whoever its player is.
 */
class PlayHandlerCounters1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    private static Object read(Object modern, String field) throws ReflectiveOperationException {
        var f = ServerGamePacketListenerImpl.class.getDeclaredField(field);
        f.setAccessible(true);
        return f.get(modern);
    }

    @Test
    void whatAModWritesIsWhatTheServerChecks() throws Exception {
        var player = AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
        var modern = Allocated.of(ServerGamePacketListenerImpl.class);
        player.connection = modern;
        var handler = new NetHandlerPlayServer(new EntityPlayerMP(player));

        NetHandlerPlayServer.mcc$set$chatSpamThresholdCount(handler, 180);
        assertEquals(180, NetHandlerPlayServer.mcc$get$chatSpamThresholdCount(handler));
        assertEquals(180, read(modern, "chatSpamTickCount"));

        NetHandlerPlayServer.mcc$set$floating(handler, true);
        assertTrue(NetHandlerPlayServer.mcc$get$floating(handler));
        assertEquals(true, read(modern, "clientIsFloating"));
        assertFalse(NetHandlerPlayServer.mcc$get$vehicleFloating(handler), "the two flags are apart");

        NetHandlerPlayServer.mcc$set$vehicleFloating(handler, true);
        assertTrue(NetHandlerPlayServer.mcc$get$vehicleFloating(handler));
        assertEquals(true, read(modern, "clientVehicleIsFloating"));

        NetHandlerPlayServer.mcc$set$vehicleFloatingTickCount(handler, 55);
        assertEquals(55, NetHandlerPlayServer.mcc$get$vehicleFloatingTickCount(handler));
        assertEquals(55, read(modern, "aboveGroundVehicleTickCount"));
        assertEquals(0, read(modern, "aboveGroundTickCount"));
    }

    private static final class Ticked extends ServerGamePacketListenerImpl {
        int ticks;

        private Ticked() {
            super(null, null, null, null);
        }

        @Override
        public void tick() {
            ticks++;
        }
    }

    @Test
    void updateTicksTheHandlerOfAnyPlayer() throws Exception {
        var player = AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
        var modern = Allocated.of(Ticked.class);
        player.connection = modern;
        new NetHandlerPlayServer(new EntityPlayerMP(player)).update();
        assertEquals(1, modern.ticks);
    }
}
