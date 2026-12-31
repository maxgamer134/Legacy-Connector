package org.kylebeep.legacyconnector.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSpawnEvent;
import org.junit.jupiter.api.Test;

class BusAsItWas1710Test {
    /** Refuses every special spawn. */
    public static final class Refuses {
        @SubscribeEvent
        public void on(LivingSpawnEvent.SpecialSpawn event) {
            event.setCanceled(true);
        }
    }

    private static boolean refused() {
        return MinecraftForge.EVENT_BUS.post(new LivingSpawnEvent.SpecialSpawn(null, null, 1, 0, 0));
    }

    @Test
    void onlyWhatCameLaterGoes() {
        var first = new Refuses();
        MinecraftForge.EVENT_BUS.register(first);
        try {
            var bus = BusAsItWas1710.now();
            MinecraftForge.EVENT_BUS.register(new Refuses());
            bus.restore();
            assertTrue(refused(), "the listener that was there stays");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(first);
        }
        assertFalse(refused());
    }
}
