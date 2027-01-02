package org.kylebeep.legacyconnector.v1_16_5.client.pipeline;

import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * Forge 36's {@code BlockInfo}: the block a vertex lighter lights (level, position, state), its tint colours, its offset, its flat light (the packed
 * light of the block and of its six neighbours, {@link #updateFlatLighting}) and its smooth-light matrix ({@link #updateLightMatrix}: translucency, sky
 * and block light and shade of the 3 x 3 x 3 blocks around it, and the light of each corner seen along each axis). The lighters light with NeoForge's
 * quad lighters ({@link VertexLighterFlat1165}); the matrix is Forge 36's own computation, kept for mods that read it.
 */
public class BlockInfo1165 {
    /** Built on first use: a Minecraft class loaded by this helper's own initialiser could not be mixed into any more (HelperStaticInitTest). */
    private static final class Sides {
        static final Direction[] SIDES = Direction.values();
    }
    private final BlockColors colors;
    private BlockAndTintGetter world;
    private BlockState state;
    private BlockPos blockPos;
    private int cachedTint = -1;
    private int cachedMultiplier = -1;
    private float shx, shy, shz;
    /** Forge 36's packed light: the block's own at 0, the neighbour on each side at {@code side.ordinal() + 1}. */
    private final int[] packed = new int[7];
    private boolean full;
    /** Forge 36's matrix of the 3 x 3 x 3 blocks around the block: translucent, sky light, block light (0..15), shade brightness. */
    private final boolean[][][] t = new boolean[3][3][3];
    private final int[][][] s = new int[3][3][3];
    private final int[][][] b = new int[3][3][3];
    private final float[][][] ao = new float[3][3][3];
    /** Forge 36's corner light per axis (0 x, 1 y, 2 z) and corner, in 0..1 (the sum of four 0..15 levels over 60). */
    private final float[][][][] skyLight = new float[3][2][2][2];
    private final float[][][][] blockLight = new float[3][2][2][2];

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

    /** Forge 37 to 40's name for {@link #setWorld}. */
    public void setLevel(BlockAndTintGetter level) {
        setWorld(level);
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

    /** Forge 36's corner light: four levels, a dark one next to a translucent block taking its neighbours' light less one, summed over 60. */
    private static float combine(int c, int s1, int s2, int s3, boolean t0, boolean t1, boolean t2, boolean t3) {
        if (c == 0 && !t0) c = Math.max(0, Math.max(s1, s2) - 1);
        if (s1 == 0 && !t1) s1 = Math.max(0, c - 1);
        if (s2 == 0 && !t2) s2 = Math.max(0, c - 1);
        if (s3 == 0 && !t3) s3 = Math.max(0, Math.max(s1, s2) - 1);
        return (float) (c + s1 + s2 + s3) / 60.0F;
    }

    /** Forge 36's smooth-light matrix (read through {@link #getTranslucent}, {@link #getSkyLight}, {@link #getBlockLight} and {@link #getAo}). */
    public void updateLightMatrix() {
        if (world == null || blockPos == null) return;
        for (int x = 0; x <= 2; x++) {
            for (int y = 0; y <= 2; y++) {
                for (int z = 0; z <= 2; z++) {
                    BlockPos pos = blockPos.offset(x - 1, y - 1, z - 1);
                    BlockState around = world.getBlockState(pos);
                    t[x][y][z] = around.getLightBlock(world, pos) < 15;
                    int brightness = LevelRenderer.getLightColor(world, pos);
                    s[x][y][z] = LightTexture.sky(brightness);
                    b[x][y][z] = LightTexture.block(brightness);
                    ao[x][y][z] = around.getShadeBrightness(world, pos);
                }
            }
        }
        BlockState own = state != null ? state : world.getBlockState(blockPos);
        for (Direction side : Sides.SIDES) {
            BlockPos pos = blockPos.relative(side);
            BlockState neighbour = world.getBlockState(pos);
            BlockState thisShape = own.canOcclude() && own.useShapeForLightOcclusion() ? own : Blocks.AIR.defaultBlockState();
            BlockState otherShape = neighbour.canOcclude() && neighbour.useShapeForLightOcclusion() ? neighbour : Blocks.AIR.defaultBlockState();
            if (neighbour.getLightBlock(world, pos) == 15 || Shapes.faceShapeOccludes(thisShape.getFaceOcclusionShape(world, blockPos, side),
                    otherShape.getFaceOcclusionShape(world, pos, side.getOpposite()))) {
                int x = side.getStepX() + 1;
                int y = side.getStepY() + 1;
                int z = side.getStepZ() + 1;
                s[x][y][z] = Math.max(s[1][1][1] - 1, s[x][y][z]);
                b[x][y][z] = Math.max(b[1][1][1] - 1, b[x][y][z]);
            }
        }
        for (int x = 0; x < 2; x++) {
            for (int y = 0; y < 2; y++) {
                for (int z = 0; z < 2; z++) {
                    int x1 = x * 2;
                    int y1 = y * 2;
                    int z1 = z * 2;
                    int sxyz = s[x1][y1][z1];
                    int bxyz = b[x1][y1][z1];
                    boolean txyz = t[x1][y1][z1];
                    int sxz = s[x1][1][z1], sxy = s[x1][y1][1], syz = s[1][y1][z1];
                    int bxz = b[x1][1][z1], bxy = b[x1][y1][1], byz = b[1][y1][z1];
                    boolean txz = t[x1][1][z1], txy = t[x1][y1][1], tyz = t[1][y1][z1];
                    int sx = s[x1][1][1], sy = s[1][y1][1], sz = s[1][1][z1];
                    int bx = b[x1][1][1], by = b[1][y1][1], bz = b[1][1][z1];
                    boolean tx = t[x1][1][1], ty = t[1][y1][1], tz = t[1][1][z1];
                    // the far corner counts only when light can reach it past one of the two edge blocks
                    boolean cx = txz || txy, cy = txy || tyz, cz = tyz || txz;
                    skyLight[0][x][y][z] = combine(sx, sxz, sxy, cx ? sxyz : sx, tx, txz, txy, cx ? txyz : tx);
                    blockLight[0][x][y][z] = combine(bx, bxz, bxy, cx ? bxyz : bx, tx, txz, txy, cx ? txyz : tx);
                    skyLight[1][x][y][z] = combine(sy, sxy, syz, cy ? sxyz : sy, ty, txy, tyz, cy ? txyz : ty);
                    blockLight[1][x][y][z] = combine(by, bxy, byz, cy ? bxyz : by, ty, txy, tyz, cy ? txyz : ty);
                    skyLight[2][x][y][z] = combine(sz, syz, sxz, cz ? sxyz : sz, tz, tyz, txz, cz ? txyz : tz);
                    blockLight[2][x][y][z] = combine(bz, byz, bxz, cz ? bxyz : bz, tz, tyz, txz, cz ? txyz : tz);
                }
            }
        }
    }

    /** Forge 36: whether the block's collision shape is a full cube, and the packed light of the block and of its six neighbours. */
    public void updateFlatLighting() {
        if (world == null || blockPos == null) return;
        BlockState own = state != null ? state : world.getBlockState(blockPos);
        full = Block.isShapeFullBlock(own.getCollisionShape(world, blockPos));
        packed[0] = LevelRenderer.getLightColor(world, blockPos);
        for (Direction side : Sides.SIDES) packed[side.ordinal() + 1] = LevelRenderer.getLightColor(world, blockPos.relative(side));
    }

    public BlockAndTintGetter getWorld() {
        return world;
    }

    /** Forge 37 to 40's name for {@link #getWorld}. */
    public BlockAndTintGetter getLevel() {
        return world;
    }

    public BlockState getState() {
        return state;
    }

    public BlockPos getBlockPos() {
        return blockPos;
    }

    /** Forge 36: whether each block of the 3 x 3 x 3 matrix lets light through ({@link #updateLightMatrix}). */
    public boolean[][][] getTranslucent() {
        return t;
    }

    /** Forge 36: the sky light of each corner along each axis, 0..1 ({@link #updateLightMatrix}). */
    public float[][][][] getSkyLight() {
        return skyLight;
    }

    /** Forge 36: the block light of each corner along each axis, 0..1 ({@link #updateLightMatrix}). */
    public float[][][][] getBlockLight() {
        return blockLight;
    }

    /** Forge 36: the shade brightness of each block of the 3 x 3 x 3 matrix ({@link #updateLightMatrix}). */
    public float[][][] getAo() {
        return ao;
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

    /** Forge 36's {@code getPackedLight()}: the packed light {@link #updateFlatLighting} read (the block's at 0, side {@code s} at {@code s.ordinal() + 1}). */
    public int[] getPackedLight() {
        return packed;
    }

    public boolean isFullCube() {
        return full;
    }

    public int getCachedTint() {
        return cachedTint;
    }

    public int getCachedMultiplier() {
        return cachedMultiplier;
    }
}
