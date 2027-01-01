package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.12.2 renderers of mods that this layer calls itself: one that throws leaves no matrix and no translation to what is drawn after it. */
class FailedDrawPlaces1122Test {
    private final PoseStack pose = new PoseStack();
    private int calls;

    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    @BeforeEach
    void begin() {
        RenderContext.resetState();
        RenderContext.beginWorld(pose, type -> null, 0, OverlayTexture.NO_OVERLAY);
        RenderContext.translate(1, 2, 3);
    }

    @AfterEach
    void end() {
        RenderContext.end();
        Tessellator.getInstance().getBuffer().setTranslation(0, 0, 0);
        RenderContext.resetState();
    }

    private void breakDown() {
        calls++;
        RenderContext.push();
        RenderContext.translate(5, 6, 7);
        Tessellator.getInstance().getBuffer().setTranslation(-120, 64, 300);
        throw new IllegalStateException("the renderer");
    }

    private void leavesNothing(Runnable draw) {
        Matrix4f before = new Matrix4f(pose.last().pose());
        draw.run();
        assertEquals(1, calls);
        assertEquals(before, pose.last().pose());
        assertEquals(0, Tessellator.getInstance().getBuffer().xOffset);
    }

    @Test
    void aPlayerRendererOfAMod() {
        var renderer = new RenderPlayer(null, false) {
            @Override
            public void doRender(AbstractClientPlayer player, double x, double y, double z, float yaw, float partialTicks) {
                breakDown();
            }
        };
        leavesNothing(() -> assertFalse(ClientEvents1122.drawByMod(renderer, null, false, new double[] {0, 0, 0}, 0, 0), "the game draws its own"));
    }

    @Test
    void theRendererACoremodChose() {
        var renderer = new Render<Entity>(null) {
            @Override
            public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
                breakDown();
            }

            @Override
            protected legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getEntityTexture(Entity entity) {
                return null;
            }
        };
        leavesNothing(() -> CoremodSitesBodies1122.drawWith(renderer, null, null, 0, 0, 0, 0, 0, pose, type -> null, 0));
    }

    public static class Shown extends TileEntity {}

    /** Called by mods in the middle of their own item renderers. */
    @Test
    void theTileEntityOfAnItem() {
        Item item = new Item();
        ForgeHooksClient.registerTESRItemStack(item, 0, Shown.class);
        var renderers = TileEntityRendererDispatcher.instance.renderers;
        renderers.put(Shown.class, new TileEntitySpecialRenderer<TileEntity>() {
            @Override
            public void render(TileEntity te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
                breakDown();
            }
        });
        try {
            leavesNothing(() -> LegacyItemStackRenderer1122.drawRegisteredTile(new ItemStack(item)));
        } finally {
            renderers.remove(Shown.class);
        }
    }
}
