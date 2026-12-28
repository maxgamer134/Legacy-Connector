package org.kylebeep.legacyconnector.v1_18_2.fluids;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import org.joml.Vector3f;

/** A fluid type's client extension that answers everything from another one; subclasses change what they are for. */
public class FluidExtensionView implements IClientFluidTypeExtensions {
    protected final IClientFluidTypeExtensions original;

    public FluidExtensionView(IClientFluidTypeExtensions original) {
        this.original = original;
    }

    @Override
    public boolean renderFluid(FluidState fluidState, BlockAndTintGetter getter, BlockPos pos, VertexConsumer vertexConsumer, BlockState blockState) {
        return original.renderFluid(fluidState, getter, pos, vertexConsumer, blockState);
    }

    @Override
    public int getTintColor() {
        return original.getTintColor();
    }

    @Override
    public Identifier getStillTexture() {
        return original.getStillTexture();
    }

    @Override
    public Identifier getFlowingTexture() {
        return original.getFlowingTexture();
    }

    @Override
    public Identifier getOverlayTexture() {
        return original.getOverlayTexture();
    }

    @Override
    public Identifier getRenderOverlayTexture(Minecraft mc) {
        return original.getRenderOverlayTexture(mc);
    }

    @Override
    public void renderOverlay(Minecraft mc, PoseStack poseStack) {
        original.renderOverlay(mc, poseStack);
    }

    @Override
    public Vector3f modifyFogColor(Camera camera, float partialTick, ClientLevel level, int renderDistance, float darkenWorldAmount, Vector3f fluidFogColor) {
        return original.modifyFogColor(camera, partialTick, level, renderDistance, darkenWorldAmount, fluidFogColor);
    }

    @Override
    public void modifyFogRender(Camera camera, FogRenderer.FogMode mode, float renderDistance, float partialTick, float nearDistance, float farDistance,
            FogShape shape) {
        original.modifyFogRender(camera, mode, renderDistance, partialTick, nearDistance, farDistance, shape);
    }

    @Override
    public Identifier getStillTexture(FluidState state, BlockAndTintGetter getter, BlockPos pos) {
        return original.getStillTexture(state, getter, pos);
    }

    @Override
    public Identifier getFlowingTexture(FluidState state, BlockAndTintGetter getter, BlockPos pos) {
        return original.getFlowingTexture(state, getter, pos);
    }

    @Override
    public Identifier getOverlayTexture(FluidState state, BlockAndTintGetter getter, BlockPos pos) {
        return original.getOverlayTexture(state, getter, pos);
    }

    @Override
    public int getTintColor(FluidState state, BlockAndTintGetter getter, BlockPos pos) {
        return original.getTintColor(state, getter, pos);
    }

    @Override
    public int getTintColor(FluidStack stack) {
        return original.getTintColor(stack);
    }

    @Override
    public Identifier getStillTexture(FluidStack stack) {
        return original.getStillTexture(stack);
    }

    @Override
    public Identifier getFlowingTexture(FluidStack stack) {
        return original.getFlowingTexture(stack);
    }

    @Override
    public Identifier getOverlayTexture(FluidStack stack) {
        return original.getOverlayTexture(stack);
    }
}
