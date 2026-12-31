package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** RenderPlayer.renderEquippedItems of 1.7.10 (bytecode 34-37): a player its renderer draws shows the arrows stuck in it. */
class PlayerStuckArrows1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class Probe extends RenderPlayer {
        int arrows;

        @Override
        public void renderArrowsStuckInEntity(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, float partialTicks) {
            arrows++;
        }
    }

    @Test
    void theRendererDrawsThem() throws Exception {
        // without models the helmet, cape and held item draw nothing; the helmet step would still read the inventory
        Probe renderer = Allocated.of(Probe.class);
        var player = Allocated.of(legacyconnector.v1_7_10.net.minecraft.client.entity.EntityOtherPlayerMP.class);
        player.mcc$username = "Alex"; // asked for: one name has ears
        var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        NoHelmet noHelmet = new NoHelmet();
        bus.register(noHelmet);
        try {
            renderer.renderEquippedItems((legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer) player, 0.0F);
        } finally {
            bus.unregister(noHelmet);
        }
        assertEquals(1, renderer.arrows);
    }

    public static final class NoHelmet {
        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void onPre(legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Specials.Pre e) {
            e.renderHelmet = false;
        }
    }
}
