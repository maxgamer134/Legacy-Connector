package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.ItemRenderer;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** The first person as 1.7.10's ItemRenderer.renderItemInFirstPerson drew it, where a mod takes part in it. The places were worked out from its steps by hand. */
class OldHand1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static void at(PoseStack pose, float x, float y, float z, double wx, double wy, double wz) {
        Vector3f got = pose.last().pose().transformPosition(new Vector3f(x, y, z));
        assertEquals(0, got.distance((float) wx, (float) wy, (float) wz), 2e-3, got + " for " + wx + " " + wy + " " + wz);
    }

    private static PoseStack map(float swing, float raised, float pitch) {
        PoseStack pose = new PoseStack();
        MapHand1710.toArms(pose, swing, raised, pitch);
        MapHand1710.toMap(pose, swing);
        return pose;
    }

    @Test
    void aMapSwingsAsAnyHeldItem() {
        at(map(0, 1, 0), 64, 64, 0, 0, -0.46, -0.72);
        at(map(0, 1, 0), 0, 0, 0, -0.38, -0.4269, -1.0986);
        at(map(0.25F, 1, 0), 64, 64, 0, -0.4, -0.46, -0.8614);
        at(map(0.25F, 1, 0), 0, 0, 0, -0.8464, -0.4103, -0.5663);
        at(map(0.5F, 1, 0), 64, 64, 0, -0.3183, -0.6528, -0.92);
        at(map(0.75F, 1, 0), 64, 64, 0, -0.1634, -0.6092, -0.8614);
        at(map(0.5F, 1, 45), 64, 64, 0, -0.3183, -0.165, -0.92);
        at(map(0, 0.5F, 0), 64, 64, 0, 0, -1.06, -0.72);
        for (int side : new int[] {-1, 1}) {
            PoseStack arm = new PoseStack();
            MapHand1710.toArms(arm, 0, 1, 0);
            MapHand1710.toArm(arm, side);
            at(arm, 0, 0, 0, 1.1 * side, -0.5123, -0.1223);
        }
    }

    /** A mod that draws the hand itself, from a matrix of its own. */
    @Test
    void aHandDrawnByAModStartsFromItsMatrix() {
        for (float up : new float[] {0, 1}) {
            PoseStack callers = new PoseStack();
            callers.translate(0, up, 0);
            Object before = FirstPersonPose.begin(callers, 0, 1);
            PoseStack pose = new PoseStack();
            try {
                assertTrue(FirstPersonPose.apply(pose, false, false));
            } finally {
                FirstPersonPose.end(before);
            }
            at(pose, 0, 0, 0, 0.56, -0.52 + up, -0.72);
            at(pose, 1, 0, 0, 0.56 + 0.4 * Math.sqrt(0.5), -0.52 + up, -0.72 - 0.4 * Math.sqrt(0.5));
            at(pose, 0, 1, 0, 0.56, -0.12 + up, -0.72);
        }
        assertFalse(FirstPersonPose.apply(new PoseStack(), false, false), "nothing is left behind");
    }

    @Test
    void theStackAModPutsIntoTheRendererIsShown() throws Exception {
        ItemRenderer renderer = Allocated.of(ItemRenderer.class);
        var held = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
        var other = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND);
        assertSame(held, renderer.mcc$shown(held));
        renderer.itemToRender = ItemStack.mcc$wrap(other);
        assertSame(other, renderer.mcc$shown(held));
        Allocated.set(renderer, ItemRenderer.class, "mcc$lastSyncedItem", renderer.itemToRender);
        assertSame(held, renderer.mcc$shown(held));
        renderer.itemToRender = null;
        assertTrue(renderer.mcc$shown(held).isEmpty(), "the bare arm");
    }

    @Test
    void anItemRendererRunsOnceForEachPass() {
        class Dyed extends Item {
            final boolean several;

            Dyed(boolean several) {
                this.several = several;
            }

            @Override public boolean requiresMultipleRenderPasses() { return several; }
            @Override public int getRenderPasses(int meta) { return 2; }
            @Override public int getColorFromItemStack(ItemStack stack, int pass) { return pass == 0 ? 0xFF0000 : 0x0000FF; }
        }
        for (boolean several : new boolean[] {false, true}) {
            List<String> drawn = new ArrayList<>();
            RenderContext.beginItem(new PoseStack(), null, 0, 0);
            try {
                RenderContext.color(1, 0, 0, 1);
                LegacyItemRenderer.passes(new ItemStack(new Dyed(several)), () -> {
                    drawn.add(java.util.Arrays.toString(colour()));
                    var hand = RenderContext.pose().last().pose();
                    assertEquals(0, hand.m30(), "each pass starts from the hand");
                    RenderContext.pose().translate(1, 0, 0); // a renderer that turns the hand's matrix, below the one Forge gave it
                });
            } finally {
                RenderContext.endItem();
            }
            assertEquals(several ? List.of("[1.0, 0.0, 0.0]", "[0.0, 0.0, 1.0]") : List.of("[1.0, 0.0, 0.0]"), drawn);
        }
    }

    private static float[] colour() {
        float[] all = new float[4];
        RenderContext.colorNow(all);
        return java.util.Arrays.copyOf(all, 3);
    }
}
