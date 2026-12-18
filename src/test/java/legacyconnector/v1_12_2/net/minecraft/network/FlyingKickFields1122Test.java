package legacyconnector.v1_12_2.net.minecraft.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The modern handler fields behind 1.12's flying-kick fields exist with the types the accessors expect. */
class FlyingKickFields1122Test {
    @Test
    void modernFieldsExist() throws ReflectiveOperationException {
        Class<?> c = net.minecraft.server.network.ServerGamePacketListenerImpl.class;
        assertEquals(boolean.class, c.getDeclaredField("clientIsFloating").getType());
        assertEquals(boolean.class, c.getDeclaredField("clientVehicleIsFloating").getType());
        assertEquals(int.class, c.getDeclaredField("aboveGroundTickCount").getType());
        assertEquals(int.class, c.getDeclaredField("aboveGroundVehicleTickCount").getType());
    }

    @Test
    void accessorsWithoutAPlayerKeepDefaults() {
        NetHandlerPlayServer h = new NetHandlerPlayServer((legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP) null);
        assertEquals(false, NetHandlerPlayServer.mcc$get$floating(h));
        assertEquals(0, NetHandlerPlayServer.mcc$get$vehicleFloatingTickCount(h));
        NetHandlerPlayServer.mcc$set$vehicleFloating(h, true); // no modern handler: nothing to write, no exception
    }
}
