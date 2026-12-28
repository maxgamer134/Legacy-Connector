package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;

/** What {@link CornerLight1122#draw} writes: every face of the list, in the list's order, with the light Forge gave it. */
class CornerLight1122DrawTest {
    private static final BlockPos AT = new BlockPos(3, 70, -5);
    private static final float[][] UP = {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}};
    private static final float[][] WEST = {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}};
    private static BlockState cube;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState();
        if (BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        Block legacy = new Block(Material.ROCK) {};
        var modern = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        legacy.mcc$modern = modern;
        cube = modern.defaultBlockState().setValue(Legacy1122Block.META, 0);
    }

    /** The block alone in air, with the sky's light where the map says and none elsewhere. */
    private record View(Map<BlockPos, Integer> sky) implements BlockAndTintGetter {
        @Override public float getShade(Direction d, boolean shade) { return 1; }
        @Override public LevelLightEngine getLightEngine() { throw new UnsupportedOperationException(); }
        @Override public int getBrightness(LightLayer layer, BlockPos pos) { return layer == LightLayer.SKY ? sky.getOrDefault(pos, 0) : 0; }
        @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) { return -1; }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) { return pos.equals(AT) ? cube : Blocks.AIR.defaultBlockState(); }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public int getHeight() { return 384; }
        @Override public int getMinBuildHeight() { return -64; }
    }

    /** Keeps the faces as they are written, with the light of their first corner. */
    private static final class Written implements VertexConsumer {
        final List<BakedQuad> faces = new ArrayList<>();
        final List<Integer> sky = new ArrayList<>();

        @Override
        public void putBulkData(PoseStack.Pose pose, BakedQuad quad, float[] brightness, float red, float green, float blue, float alpha, int[] lightmap, int overlay,
                boolean readAlpha) {
            faces.add(quad);
            sky.add(lightmap[0] >> 20);
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    private static BakedQuad face(Direction side, float[][] at, boolean ambientOcclusion, int x, int y, int z) {
        int[] v = new int[32];
        for (int i = 0; i < 4; i++) {
            for (int a = 0; a < 3; a++) v[i * 8 + a] = Float.floatToRawIntBits(at[i][a]);
            v[i * 8 + 7] = x & 0xFF | (y & 0xFF) << 8 | (z & 0xFF) << 16;
        }
        return new BakedQuad(v, -1, side, null, true, ambientOcclusion);
    }

    private static Written draw(List<BakedQuad> quads, boolean smooth, Map<BlockPos, Integer> sky) {
        Written out = new Written();
        assertTrue(CornerLight1122.draw(quads, smooth, new View(sky), cube, AT, new PoseStack(), out, 0).isEmpty(), "nothing is left for the game to draw on top");
        return out;
    }

    /** Faces in one plane: the later one shows. */
    @Test
    void theBaseIsWrittenBeforeItsOverlay() {
        BakedQuad base = face(Direction.UP, UP, true, 0, 127, 0);
        BakedQuad unlit = face(Direction.UP, UP, false, 0, 127, 0);
        BakedQuad overlay = face(Direction.UP, new float[][] {UP[1], UP[2], UP[3], UP[0]}, true, 0, 127, 0);
        for (List<BakedQuad> list : List.of(List.of(base, overlay), List.of(overlay, base), List.of(unlit, overlay), List.of(overlay, unlit), List.of(base, unlit, overlay))) {
            List<BakedQuad> written = draw(list, true, Map.of()).faces;
            assertEquals(list.size(), written.size(), "each face once");
            for (int i = 0; i < list.size(); i++) assertSame(list.get(i), written.get(i), "face " + i);
        }
    }

    /** Forge took a normal as straight from 0.95 on: a packed one that lost a little still gets the light of the place its face looks into. */
    @Test
    void anAlmostStraightFaceOfACubeIsLitFromOutside() {
        BakedQuad ramp = face(Direction.UP, new float[][] {{0, 0, 0}, {0, 0, 1}, {1, 1, 1}, {1, 1, 0}}, true, -90, 90, 0);
        Map<BlockPos, Integer> sky = Map.of(AT.above(), 15, AT.west(), 9, AT, 2);
        for (int straight = 121; straight <= 127; straight++) {
            Written out = draw(List.of(ramp, face(Direction.UP, UP, true, 5, straight, 0), face(Direction.WEST, WEST, true, -straight, 0, 5)), false, sky);
            assertEquals(List.of(2, 15, 9), out.sky, "normal " + straight);
        }
        assertEquals(List.of(2, 2), draw(List.of(ramp, face(Direction.UP, UP, true, 40, 120, 0)), false, sky).sky, "0.945 is not");
    }
}
