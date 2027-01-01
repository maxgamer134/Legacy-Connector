package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import org.joml.Matrix4f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** A 1.12.2 coremod's hook at the end of RenderBoat.renderMultipass, for a boat of the game itself. */
public class BoatPassPlace1122Test {
    static EntityBoat drawn;
    static float partial;
    static Matrix4f at;

    public static void hook(EntityBoat boat, float partialTicks) {
        drawn = boat;
        partial = partialTicks;
        at = new Matrix4f(RenderContext.pose().last().pose());
        GlStateManager.translate(5.0F, 0.0F, 0.0F); // never given back
    }

    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    @Test
    void theHookDrawsOnTheGamesBoat() throws Exception {
        var boat = new Boat(EntityType.BOAT, org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()).withWorldData());
        var pose = new PoseStack();
        pose.translate(1.0F, 2.0F, 3.0F);
        var before = new Matrix4f(pose.last().pose());
        drawn = null;
        CoremodSitesRender1122b.boatDrawn(boat, 0.25F, pose, type -> null, 0xF000F0);
        assertSame(null, drawn, "no coremod hooks the place");
        EnchantmentLevelLoop1122Test.with(BoatPassPlace1122Test.class, CoremodSitesRender1122b.BOAT_PASS, "hook",
                "(Llegacyconnector/v1_12_2/net/minecraft/entity/item/EntityBoat;F)V", new Class<?>[] {EntityBoat.class, float.class}, () -> {
                    CoremodSitesRender1122b.boatDrawn(boat, 0.25F, pose, type -> null, 0xF000F0);
                    assertSame(EntityBridge1122.wrap(boat), drawn);
                    assertEquals(0.25F, partial);
                    assertTrue(before.equals(at, 1.0E-6F), "it starts where the boat's model was drawn");
                    assertTrue(before.equals(pose.last().pose(), 1.0E-6F), "what it moved is not left to the game");
                });
    }

    @Test
    void theGamesRendererHasOneEndOfTheModelsMatrix() throws Exception {
        var node = new org.objectweb.asm.tree.ClassNode();
        try (var in = net.minecraft.client.renderer.entity.BoatRenderer.class.getResourceAsStream("BoatRenderer.class")) {
            new org.objectweb.asm.ClassReader(in).accept(node, 0);
        }
        int pops = 0;
        for (var m : node.methods) {
            if (!m.name.equals("render") || !m.desc.startsWith("(Lnet/minecraft/world/entity/vehicle/Boat;")) continue;
            for (var i : m.instructions) if (i instanceof org.objectweb.asm.tree.MethodInsnNode c && c.name.equals("popPose")) pops++;
        }
        assertEquals(1, pops);
    }
}
