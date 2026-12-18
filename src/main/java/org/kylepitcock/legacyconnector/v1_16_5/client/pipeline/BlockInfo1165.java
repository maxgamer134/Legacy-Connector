package org.kylepitcock.legacyconnector.v1_16_5.client.pipeline;

import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Forge 36's {@code BlockInfo}: the block a vertex lighter lights (level, position, state), its tint colours and its light. Forge 36 also kept a 3x3x3
 * light and occlusion matrix for smooth lighting; that is not kept here: {@link #getPackedLight()} is the block's own light ({@link VertexLighterFlat1165}
 * lights flat).
 */
public class BlockInfo1165 {
    private final BlockColors colors;
    private BlockAndTintGetter world;
    private BlockState state;
    private BlockPos blockPos;
    private int cachedTint = -1;
    private int cachedMultiplier = -1;
    private float shx, shy, shz;

    public BlockInfo1165(BlockColors colors) {
        this.colors = colors;
    }

    public int getColorMultiplier(int tint) {
        if (cachedTint == tint) return cachedMultiplier;
        cachedTint = tint;
        cachedMultiplier = colors == null || state == null ? -1 : colors.getColor(state, world, blockPos, tint);
        return cachedMultiplier;
    }

    public void updateShift() {
        if (state == null || world == null || blockPos == null) {
            shx = shy = shz = 0;
            return;
        }
        var offset = state.getOffset(world, blockPos);
        shx = (float) offset.x;
        shy = (float) offset.y;
        shz = (float) offset.z;
    }

    public void setWorld(BlockAndTintGetter world) {
        this.world = world;
        cachedTint = -1;
        cachedMultiplier = -1;
    }

    public void setState(BlockState state) {
        this.state = state;
        cachedTint = -1;
        cachedMultiplier = -1;
    }

    public void setBlockPos(BlockPos blockPos) {
        this.blockPos = blockPos;
        cachedTint = -1;
        cachedMultiplier = -1;
        shx = shy = shz = 0;
    }

    public void reset() {
        this.world = null;
        this.state = null;
        this.blockPos = null;
        cachedTint = -1;
        cachedMultiplier = -1;
        shx = shy = shz = 0;
    }

    /** Forge 36's light matrices are not kept (see the class comment). */
    public void updateLightMatrix() {
    }

    public void updateFlatLighting() {
    }

    public BlockAndTintGetter getWorld() {
        return world;
    }

    public BlockState getState() {
        return state;
    }

    public BlockPos getBlockPos() {
        return blockPos;
    }

    public float getShx() {
        return shx;
    }

    public float getShy() {
        return shy;
    }

    public float getShz() {
        return shz;
    }

    /** The block's packed block and sky light, as the level renderer reads it (0 without a level). */
    public int getPackedLight() {
        return world == null || blockPos == null ? 0 : LevelRenderer.getLightColor(world, state != null ? state : world.getBlockState(blockPos), blockPos);
    }

    public int getCachedTint() {
        return cachedTint;
    }

    public int getCachedMultiplier() {
        return cachedMultiplier;
    }
}
