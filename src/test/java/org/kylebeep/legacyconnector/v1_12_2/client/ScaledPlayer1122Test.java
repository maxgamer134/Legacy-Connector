package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderPlayerEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.client.CarriedPoses;

/** A mod that makes players small: pushed and scaled in {@code RenderPlayerEvent.Pre}, popped in {@code Post}. */
class ScaledPlayer1122Test {
    public static class Small {
        @SubscribeEvent
        public void before(RenderPlayerEvent.Pre e) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(e.getX(), e.getY(), e.getZ());
            GlStateManager.scale(0.5F, 0.5F, 0.5F);
            GlStateManager.translate(-e.getX(), -e.getY(), -e.getZ());
        }

        @SubscribeEvent
        public void after(RenderPlayerEvent.Post e) {
            GlStateManager.popMatrix();
        }
    }

    private static final class Standing extends PlayerRenderer {
        private Standing() {
            super(null, false);
        }

        @Override
        public Vec3 getRenderOffset(AbstractClientPlayer entity, float partialTicks) {
            return Vec3.ZERO;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static float top(PoseStack pose) {
        return pose.last().pose().transformPosition(new Vector3f(0, 2, 0)).y;
    }

    @Test
    void theModelBetweenTheTwoEventsIsSmall() throws Exception {
        var handler = new Small();
        MinecraftForge.EVENT_BUS.register(handler);
        try (var drawn = new DrawnPlayer1122()) {
            var renderer = Allocated.of(Standing.class);
            PoseStack pose = DrawnPlayer1122.dispatched(0);
            Object outer = CarriedPoses.open(pose, drawn.player);
            DrawnPlayer1122.hear("onPlayerPre", new net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre(drawn.player, renderer, 1, pose, null, 0));
            Object inner = CarriedPoses.open(pose, drawn.player);
            DrawnPlayer1122.hear("onLivingPre", new net.neoforged.neoforge.client.event.RenderLivingEvent.Pre<>(drawn.player, renderer, 1, pose, null, 0));
            assertEquals(DrawnPlayer1122.Y + 1, top(pose), 1e-4, "half as high, its feet where they were");
            DrawnPlayer1122.hear("onLivingPost", new net.neoforged.neoforge.client.event.RenderLivingEvent.Post<>(drawn.player, renderer, 1, pose, null, 0));
            CarriedPoses.close(inner);
            DrawnPlayer1122.hear("onPlayerPost", new net.neoforged.neoforge.client.event.RenderPlayerEvent.Post(drawn.player, renderer, 1, pose, null, 0));
            assertEquals(DrawnPlayer1122.Y + 2, top(pose), 1e-4, "Post ends it");
            CarriedPoses.close(outer);
            pose.popPose();
            assertTrue(pose.clear());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(handler);
        }
    }
}
