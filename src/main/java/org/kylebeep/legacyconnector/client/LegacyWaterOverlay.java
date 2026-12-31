package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/**
 * The underwater picture over the screen with the eyes in a legacy mod's own water. 1.7.10 and 1.12.2 (ItemRenderer.renderOverlays) drew it inside every
 * block of the water material, half see-through; the game of today asks for its own water fluid, so inside a mod's water the tint was missing.
 */
public final class LegacyWaterOverlay {
    private LegacyWaterOverlay() {}

    private static final ResourceLocation UNDERWATER = ResourceLocation.withDefaultNamespace("textures/misc/underwater.png");
    /** ItemRenderer.renderWaterOverlayTexture (1.12.2), renderWarpedTextureOverlay (1.7.10): the alpha of the colour. */
    private static final float ALPHA = 0.5F;

    /** Never for a spectator. {@code afterFire}: 1.7.10 drew the fire first and the water over it, 1.12.2 the water first. */
    public static void draw(Player player, PoseStack pose, boolean afterFire) {
        if (player.isSpectator() || player.isEyeInFluid(net.minecraft.tags.FluidTags.WATER) && !org.kylebeep.legacyconnector.core.ModsWater.eyes(player)) return;
        var block = player.level().getBlockState(eyes(player)).getBlock();
        if (afterFire ? !(block instanceof LegacyBlockAdapter) : !(block instanceof Legacy1122Block)) return;
        if (!insideLegacyWater(player, block)) return;
        if (net.neoforged.neoforge.client.ClientHooks.renderWaterOverlay(player, pose)) return;
        var level = player.level();
        float light = LightTexture.getBrightness(level.dimensionType(), level.getMaxLocalRawBrightness(eyes(player)));
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, UNDERWATER);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(light, light, light, ALPHA);
        float u = -player.getYRot() / 64.0F, v = player.getXRot() / 64.0F;
        var matrix = pose.last().pose();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(matrix, -1.0F, -1.0F, -0.5F).setUv(4.0F + u, 4.0F + v);
        buffer.addVertex(matrix, 1.0F, -1.0F, -0.5F).setUv(u, 4.0F + v);
        buffer.addVertex(matrix, 1.0F, 1.0F, -0.5F).setUv(u, v);
        buffer.addVertex(matrix, -1.0F, 1.0F, -0.5F).setUv(4.0F + u, v);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }

    private static BlockPos eyes(Player player) {
        return BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
    }

    /** The old game's own question (Entity.isInsideOfMaterial), asked only when the block at the eyes is a legacy one. */
    private static boolean insideLegacyWater(Player player, net.minecraft.world.level.block.Block block) {
        try {
            if (block instanceof Legacy1122Block) {
                var view = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(player);
                return view != null && view.isInsideOfMaterial(legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER);
            }
            if (block instanceof LegacyBlockAdapter) {
                var view = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(player);
                return view != null && view.isInsideOfMaterial(legacyconnector.v1_7_10.net.minecraft.block.material.Material.water);
            }
        } catch (RuntimeException | LinkageError e) {
            // a block that fails to answer has no water in it
        }
        return false;
    }
}
