package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.Entity;

/** 1.14 client members the offline probe found mods need (mc-calls.tsv of this stage). */
public final class Probed1144 {
    private Probed1144() {}

    /** 1.14's {@code EntityRenderer.renderFlame}: the game draws a burning entity's fire itself since 1.15. */
    public static void renderFlame(EntityRenderer<?> renderer, Entity entity, double x, double y, double z, float partialTicks) {}

    /** 1.14's {@code EntityRenderer.renderShadow}: the game draws the shadow itself since 1.15. */
    public static void renderShadow(EntityRenderer<?> renderer, Entity entity, double x, double y, double z, float yaw, float partialTicks) {}

    /** 1.14's {@code onlySolidLayers} (the outline pass): an outline is a render type of its own since 1.15. */
    public static boolean onlySolidLayers(LivingEntityRenderer<?, ?> renderer) {
        return false;
    }

    public static void onlySolidLayers(LivingEntityRenderer<?, ?> renderer, boolean value) {}

    /** 1.14's {@code renderRightHand(player)}: drawn where the mod's matrix stands. */
    public static void renderRightHand(PlayerRenderer renderer, AbstractClientPlayer player) {
        Render1144.immediate(buffers -> renderer.renderRightHand(new PoseStack(), buffers, Render1144.light(), player));
    }

    public static void renderLeftHand(PlayerRenderer renderer, AbstractClientPlayer player) {
        Render1144.immediate(buffers -> renderer.renderLeftHand(new PoseStack(), buffers, Render1144.light(), player));
    }

    /** 1.14's {@code NativeImage.size}: the bytes of the picture. */
    public static int imageSize(NativeImage image) {
        return image.getWidth() * image.getHeight() * image.format().components();
    }

    /** 1.14's {@code ChunkRender.compiledChunk}. */
    public static SectionRenderDispatcher.CompiledSection compiled(SectionRenderDispatcher.RenderSection section) {
        return section.getCompiled();
    }
}
