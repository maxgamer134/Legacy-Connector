package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

/** Values from the bytecode of 1.7.10 with Forge: RenderPlayer.shouldRenderPass posts before it looks at the stack, RendererLivingEntity draws the pass model above 0. */
class ArmorPasses1710Test {
    public static final class Handler {
        final List<Integer> slots = new ArrayList<>();
        int answer = -1;
        ModelBase gives;
        Runnable paints;
        boolean sneak, drawable, child;

        @SubscribeEvent
        public void on(RenderPlayerEvent.SetArmorModel e) {
            assertNull(e.stack);
            slots.add(e.slot);
            sneak = e.renderer.modelBipedMain.isSneak;
            drawable = RenderContext.pose() != null;
            child = e.renderer.modelBipedMain.isChild;
            if (paints != null) paints.run();
            if (gives != null) e.renderer.setRenderPassModel(gives);
            e.result = answer;
        }
    }

    @org.junit.jupiter.api.BeforeAll
    static void boot() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void everyPassIsPostedWhereTheHandlerCanDraw() throws Exception {
        var f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        Unsafe unsafe = (Unsafe) f.get(null);
        AbstractClientPlayer player = (AbstractClientPlayer) unsafe.allocateInstance(legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP.class);
        RenderPlayer renderer = (RenderPlayer) unsafe.allocateInstance(RenderPlayer.class);
        renderer.modelBipedMain = new ModelBiped(0.0F);
        unsafe.putObject(player, unsafe.objectFieldOffset(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class.getField("inventory")),
                new legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer(null));
        int[] drawn = new int[1];
        ModelBase own = new ModelBase() {
            @Override public void render(Entity entity, float a, float b, float c, float d, float e, float s) {
                drawn[0]++;
            }
        };
        ModelBiped posed = new ModelBiped(0.0F);
        posed.isSneak = true;
        Handler h = new Handler();
        MinecraftForge.EVENT_BUS.register(h);
        try {
            for (int pass = 0; pass < 4; pass++) assertFalse(post(player, renderer, pass, posed), "nobody answered");
            assertEquals(List.of(3, 2, 1, 0), h.slots);
            assertTrue(h.drawable);
            assertTrue(h.sneak, "a handler's model copies the pose of the player's");
            assertFalse(renderer.modelBipedMain.isSneak);
            assertFalse(h.child, "a grown player");

            h.answer = 0;
            assertTrue(post(player, renderer, 1, posed), "0: nothing is drawn for the piece");
            h.answer = 1;
            assertFalse(post(player, renderer, 1, posed), "no model given: the piece itself");
            assertEquals(0, drawn[0]);
            h.gives = own;
            assertTrue(post(player, renderer, 1, posed));
            assertEquals(1, drawn[0], "the handler's model instead of the piece");

            // RendererLivingEntity.doRender copies the three flags onto the model the last draw left, before the passes
            assertTrue(own.isChild, "as a new model starts");
            posed.isRiding = true;
            posed.onGround = 0.5F;
            for (int pass = 0; pass < 4; pass++) post(player, renderer, pass, posed);
            assertFalse(own.isChild);
            assertTrue(own.isRiding);
            assertEquals(0.5F, own.onGround);
            assertEquals(5, drawn[0]);

            // a glove the handler draws lies over the skin's sleeve, which is as large
            var types = new ArrayList<String>();
            net.minecraft.client.renderer.MultiBufferSource buffers = t -> {
                types.add(t.toString());
                return new Sink();
            };
            h.gives = null;
            h.answer = -1;
            h.paints = ArmorPasses1710Test::quad;
            ArmorPasses1710.answered(player, renderer, 1, null, null, posed, new ArmorPasses1710.Walk(0, 0, 0, 0, 0, 0), new PoseStack(), buffers, 0, 0);
            assertFalse(types.isEmpty());
            assertTrue(types.stream().allMatch(t -> t.contains("/legacy_over_skin")), types.toString());
            types.clear();
            RenderContext.beginWorld(new PoseStack(), buffers, 0, 0);
            quad();
            RenderContext.end();
            assertFalse(types.isEmpty());
            assertTrue(types.stream().noneMatch(t -> t.contains("/legacy_over_skin")), types.toString());
            h.paints = null;
            h.gives = own;

            h.answer = 16;
            assertTrue(post(player, renderer, 1, posed));
            assertEquals(7, drawn[0], "16: the undyed layer too");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(h);
            ArmorPasses1710.left = null;
        }
    }

    private static final class Sink implements com.mojang.blaze3d.vertex.VertexConsumer {
        @Override public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u, float v) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u, int v) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u, int v) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    private static void quad() {
        var gl = org.lwjgl.opengl.GL11.GL_QUADS;
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glBegin(gl);
        for (int[] at : new int[][] {{0, 0}, {1, 0}, {1, 1}, {0, 1}}) legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glVertex3f(at[0], at[1], 0);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnd();
    }

    private static boolean post(AbstractClientPlayer player, RenderPlayer renderer, int pass, ModelBiped posed) {
        return ArmorPasses1710.answered(player, renderer, pass, null, null, posed, new ArmorPasses1710.Walk(0, 0, 0, 0, 0, 0), new PoseStack(), null, 0, 0);
    }
}
