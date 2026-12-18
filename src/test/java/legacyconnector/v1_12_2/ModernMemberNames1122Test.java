package legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The private and protected members of the modern game that the 1.12.2 shim reaches by name (kick counters, frost-walk position, sky
 * darkness, held-slot sync, living update steps). A host update that renames one fails here instead of silently doing nothing in game.
 */
class ModernMemberNames1122Test {
    @Test
    void fieldsExist() {
        assertDoesNotThrow(() -> {
            var listener = net.minecraft.server.network.ServerGamePacketListenerImpl.class;
            assertEquals(boolean.class, listener.getDeclaredField("clientIsFloating").getType());
            assertEquals(boolean.class, listener.getDeclaredField("clientVehicleIsFloating").getType());
            assertEquals(int.class, listener.getDeclaredField("aboveGroundTickCount").getType());
            assertEquals(int.class, listener.getDeclaredField("aboveGroundVehicleTickCount").getType());
            assertEquals(int.class, listener.getDeclaredField("chatSpamTickCount").getType());
            assertEquals(net.minecraft.core.BlockPos.class, net.minecraft.world.entity.LivingEntity.class.getDeclaredField("lastPos").getType());
            assertEquals(int.class, net.minecraft.world.level.Level.class.getDeclaredField("skyDarken").getType());
            assertEquals(int.class, net.minecraft.client.multiplayer.MultiPlayerGameMode.class.getDeclaredField("carriedIndex").getType());
        });
    }

    @Test
    void livingStepsExist() {
        assertDoesNotThrow(() -> {
            for (String name : new String[] {"serverAiStep", "pushEntities", "updateSwingTime"}) {
                net.minecraft.world.entity.LivingEntity.class.getDeclaredMethod(name);
            }
        });
    }
}
