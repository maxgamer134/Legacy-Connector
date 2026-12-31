package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityOtherPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderPlayerEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A player that a 1.12.2 mod draws through the player renderer itself: {@code RenderPlayer.doRender} asks the events first. */
class DrawnByAMod1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class Hider {
        final List<String> heard = new ArrayList<>();

        @SubscribeEvent
        public void before(RenderPlayerEvent.Pre e) {
            heard.add("pre " + e.getX() + " " + e.getY() + " " + e.getZ() + " " + e.getPartialRenderTick());
            e.setCanceled(true);
        }

        @SubscribeEvent
        public void after(RenderPlayerEvent.Post e) {
            heard.add("post");
        }
    }

    @Test
    void aHandlerCanHideIt() throws Exception {
        var hider = new Hider();
        MinecraftForge.EVENT_BUS.register(hider);
        try (var drawn = new DrawnPlayer1122()) {
            var player = Allocated.of(EntityOtherPlayerMP.class);
            Allocated.set(player, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, "mcc$entity", drawn.player);
            Allocated.of(RenderPlayer.class).doRender(player, 1.0, 2.0, 3.0, 0.0F, 0.5F);
            assertEquals(List.of("pre 1.0 2.0 3.0 0.5"), hider.heard);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(hider);
        }
    }
}
