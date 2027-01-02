package org.kylebeep.legacyconnector.v1_16_5.client.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Loss row 31 (1.16.5): Forge 36's vertex lighters light with NeoForge's quad lighters: the flat one takes the light of the block a face looks into,
 * the smooth one interpolates it and darkens corners next to solid blocks.
 */
class VertexLighter1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final BlockPos AT = new BlockPos(0, 64, 0);

    /** A few blocks in air, with sky and block light per position (none elsewhere). */
    static final class Level implements BlockAndTintGetter {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        final Map<BlockPos, int[]> light = new HashMap<>();

        @Override public float getShade(Direction d, boolean shade) {
            if (!shade) return 1.0F;
            return switch (d) {
                case DOWN -> 0.5F;
                case UP -> 1.0F;
                case NORTH, SOUTH -> 0.8F;
                default -> 0.6F;
            };
        }
        @Override public LevelLightEngine getLightEngine() { throw new UnsupportedOperationException(); }
        @Override public int getBrightness(LightLayer layer, BlockPos pos) {
            int[] l = light.get(pos);
            return l == null ? 0 : l[layer == LightLayer.SKY ? 0 : 1];
        }
        @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) { return -1; }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) { return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public int getHeight() { return 384; }
        @Override public int getMinBuildHeight() { return -64; }
    }

    /** Keeps what the lighter passes on, per vertex: element index -> values. */
    static final class Sink implements IVertexConsumer1165 {
        final List<Map<Integer, float[]>> vertices = new ArrayList<>();
        private Map<Integer, float[]> current = new HashMap<>();

        @Override public VertexFormat getVertexFormat() { return DefaultVertexFormat.BLOCK; }
        @Override public void setQuadTint(int tint) {}
        @Override public void setQuadOrientation(Direction orientation) {}
        @Override public void setApplyDiffuseLighting(boolean diffuse) {}
        @Override public void setTexture(TextureAtlasSprite texture) {}
        @Override public void put(int element, float... data) {
            current.put(element, data.clone());
            if (element == getVertexFormat().getElements().size() - 1) {
                vertices.add(current);
                current = new HashMap<>();
            }
        }
    }

    private static final int POSITION = 0;
    private static final int COLOR = 1;
    private static final int UV0 = 2;
    private static final int UV2 = 3;
    private static final int NORMAL = 4;

    /** The top face of the block at {@link #AT} (corners west-north, west-south, east-south, east-north), with a packed light of its own. */
    private static void topFace(VertexLighterFlat1165 lighter, int ownBlock, int ownSky) {
        float[][] corners = {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}};
        for (float[] c : corners) {
            lighter.put(POSITION, c[0], c[1], c[2], 1);
            lighter.put(COLOR, 1, 1, 1, 1);
            lighter.put(UV0, 0, 0);
            lighter.put(UV2, ownBlock / 32767.0F, ownSky / 32767.0F);
            lighter.put(NORMAL, 0, 1, 0);
        }
    }

    private static VertexLighterFlat1165 lighter(VertexLighterFlat1165 lighter, Level level, Sink sink) {
        lighter.setParent(sink);
        lighter.setWorld(level);
        lighter.setBlockPos(AT);
        lighter.setState(level.getBlockState(AT));
        lighter.updateBlockInfo();
        return lighter;
    }

    private static int packed(float value) {
        return Math.round(value * 32767);
    }

    /** Forge 37 to 40 call the world a level (a 1.18.2 jar's BlockInfo is this class). */
    @Test
    void theLevelIsTheWorldUnderItsLaterName() {
        Level level = new Level();
        BlockInfo1165 info = new BlockInfo1165(null);
        info.setLevel(level);
        org.junit.jupiter.api.Assertions.assertSame(level, info.getLevel());
        org.junit.jupiter.api.Assertions.assertSame(level, info.getWorld());
    }

    @Test
    void theFlatLighterTakesTheLightOfTheBlockTheFaceLooksInto() {
        Level level = new Level();
        level.blocks.put(AT, Blocks.STONE.defaultBlockState());
        level.light.put(AT.above(), new int[] {15, 3});
        Sink sink = new Sink();
        VertexLighterFlat1165 lighter = lighter(new VertexLighterFlat1165(null), level, sink);
        topFace(lighter, 0, 0);
        assertEquals(4, sink.vertices.size());
        for (Map<Integer, float[]> v : sink.vertices) {
            assertEquals(3 * 16, packed(v.get(UV2)[0]), "block light of the block above, as a packed coordinate");
            assertEquals(15 * 16, packed(v.get(UV2)[1]), "sky light of the block above");
            assertEquals(1.0F, v.get(COLOR)[0], 1.0E-6F, "the top face is not shaded");
        }
        assertEquals(15 * 16, lighter.blockInfo.getPackedLight()[Direction.UP.ordinal() + 1] >> 16, "Forge 36's packed light of the side above");
        assertTrue(lighter.blockInfo.isFullCube());
    }

    @Test
    void aQuadsOwnLightWinsWhereItIsBrighter() {
        Level level = new Level();
        level.blocks.put(AT, Blocks.STONE.defaultBlockState());
        level.light.put(AT.above(), new int[] {4, 0});
        Sink sink = new Sink();
        topFace(lighter(new VertexLighterFlat1165(null), level, sink), 10 * 16, 0);
        for (Map<Integer, float[]> v : sink.vertices) {
            assertEquals(10 * 16, packed(v.get(UV2)[0]));
            assertEquals(4 * 16, packed(v.get(UV2)[1]));
        }
    }

    @Test
    void theSmoothLighterDarkensCornersNextToASolidBlock() {
        Level level = new Level();
        level.blocks.put(AT, Blocks.STONE.defaultBlockState());
        level.blocks.put(AT.above().east(), Blocks.STONE.defaultBlockState());
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.light.put(AT.offset(x, 1, z), new int[] {15, 0});
        Sink sink = new Sink();
        topFace(lighter(new VertexLighterSmoothAo1165(null), level, sink), 0, 0);
        float west = sink.vertices.get(0).get(COLOR)[0];
        float east = sink.vertices.get(2).get(COLOR)[0];
        assertEquals(1.0F, west, 1.0E-4F, "open corner: no occlusion");
        assertTrue(east < west, "the corner under the stone is darker: " + east);
        assertTrue(packed(sink.vertices.get(0).get(UV2)[1]) > 200, "smooth sky light near full above the open corner");
    }

    @Test
    void withoutALevelTheQuadKeepsItsLightAndGetsForge36sDiffuseShade() {
        Sink sink = new Sink();
        VertexLighterFlat1165 lighter = new VertexLighterFlat1165(null);
        lighter.setParent(sink);
        float[][] side = {{0, 0, 0}, {0, 1, 0}, {1, 1, 0}, {1, 0, 0}};
        for (float[] c : side) {
            lighter.put(POSITION, c[0], c[1], c[2], 1);
            lighter.put(COLOR, 1, 1, 1, 1);
            lighter.put(UV0, 0, 0);
            lighter.put(UV2, 64 / 32767.0F, 0);
            lighter.put(NORMAL, 0, 0, -1);
        }
        for (Map<Integer, float[]> v : sink.vertices) {
            assertEquals(64, packed(v.get(UV2)[0]));
            assertEquals(0.8F, v.get(COLOR)[0], 1.0E-6F, "north face: LightUtil.diffuseLight");
        }
    }

    @Test
    void blockInfoKeepsForge36sSmoothLightMatrix() {
        Level level = new Level();
        level.blocks.put(AT, Blocks.STONE.defaultBlockState());
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) level.light.put(AT.offset(x, 1, z), new int[] {15, 0});
        }
        BlockPos stoneAboveEast = AT.offset(1, 1, 0);
        level.blocks.put(stoneAboveEast, Blocks.STONE.defaultBlockState());
        level.light.remove(stoneAboveEast);

        BlockInfo1165 info = new BlockInfo1165(null);
        info.setWorld(level);
        info.setBlockPos(AT);
        info.setState(level.getBlockState(AT));
        info.updateLightMatrix();

        assertTrue(info.getTranslucent()[1][2][1], "air above lets light through");
        assertTrue(!info.getTranslucent()[2][2][1] && !info.getTranslucent()[1][1][1], "stone does not");
        assertEquals(0.2F, info.getAo()[1][1][1], 1.0E-6F, "a full solid block's shade brightness");
        assertEquals(1.0F, info.getAo()[1][2][1], 1.0E-6F);
        // top corners seen along y: four lit levels of 15 over 60; next to the dark stone the edge takes the light above less one (Forge 36's combine)
        assertEquals(1.0F, info.getSkyLight()[1][0][1][0], 1.0E-6F, "west corner, all four blocks lit");
        assertEquals(59.0F / 60, info.getSkyLight()[1][1][1][0], 1.0E-6F, "east corner next to the stone");
        assertEquals(0.0F, info.getBlockLight()[1][1][1][0], 1.0E-6F, "no block light anywhere");
    }
}
