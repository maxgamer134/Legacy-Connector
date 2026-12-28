package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 1.16's {@code TileEntityRenderer} (Mojang: {@code BlockEntityRenderer}), an abstract class built with the dispatcher; 1.17 made
 * {@code BlockEntityRenderer} an interface built from a {@code BlockEntityRendererProvider.Context}. The loader renames the 1.16 class to this one
 * ({@code forward/1.16.5/mc-classes.tsv}), so a legacy renderer keeps its super class, its constructor and the {@code renderer} field, and is a 1.17+
 * renderer through the interface.
 */
public abstract class BlockEntityRenderer1165<T extends BlockEntity> implements BlockEntityRenderer<T> {
    protected final BlockEntityRenderDispatcher renderer;

    public BlockEntityRenderer1165(BlockEntityRenderDispatcher renderer) {
        this.renderer = renderer;
    }

    /** Forge asked the block entity for the box it is drawn in. */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(T blockEntity) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.RenderBox1201.of(blockEntity);
    }

    // ------------------------------------------------------------------ 1.14 (forward stage Z0): 1.14.4 renderers extend this class too

    /** 1.14's renderers were built without the dispatcher (it was set on registration): the game's dispatcher. */
    public BlockEntityRenderer1165() {
        this(net.minecraft.client.Minecraft.getInstance().getBlockEntityRenderDispatcher());
    }

    /** A 1.14 renderer that extends one of the game's and has an {@code init(dispatcher)} of its own, called when it is registered. */
    public interface OldInit {
        void init(BlockEntityRenderDispatcher dispatcher);
    }

    /** 1.14's {@code init(dispatcher)}, called when the renderer is registered; this class has its dispatcher from the constructor. */
    public void init(BlockEntityRenderDispatcher dispatcher) {}

    /** 1.14's {@code bindTexture(location)}: the texture the next draw samples. */
    public void bindTexture(net.minecraft.resources.Identifier location) {
        Render1165.bind(net.minecraft.client.Minecraft.getInstance().getTextureManager(), location);
    }

    /** 1.14's {@code getLevel()}: the level being drawn. */
    public net.minecraft.world.level.Level getLevel() {
        return net.minecraft.client.Minecraft.getInstance().level;
    }

    /** 1.14's {@code getFont()}. */
    public net.minecraft.client.gui.Font getFont() {
        return net.minecraft.client.Minecraft.getInstance().font;
    }

    /** 1.14's {@code setOverlayRenderState(on)} (the breaking overlay's texture combiner): 1.15 draws that overlay itself, nothing to do. */
    public void setOverlayRenderState(boolean on) {}

    /** 1.16 name of {@link #shouldRenderOffScreen}: a legacy override is asked. */
    public boolean isGlobalRenderer(T blockEntity) {
        return false;
    }

    @Override
    public boolean shouldRenderOffScreen(T blockEntity) {
        return isGlobalRenderer(blockEntity);
    }

    /** The distance is the block entity's to say in these versions ({@link BlockEntityViews1165}). */
    @Override
    public boolean shouldRender(T blockEntity, net.minecraft.world.phys.Vec3 camera) {
        return BlockEntityViews1165.inView(blockEntity, camera, BlockEntityRenderer.super.shouldRender(blockEntity, camera));
    }
}
