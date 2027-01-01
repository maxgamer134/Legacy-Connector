package org.kylebeep.legacyconnector.compat.sodium;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockAndTintGetter;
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
import org.kylebeep.legacyconnector.v1_12_2.client.CornerLight1122;

/** A face Sodium lights gets the numbers it has without Sodium ({@link CornerLight1122#draw}), through members named as Sodium 0.8.15 names them. */
class SodiumCornerLightTest {
    private static final BlockPos AT = new BlockPos(3, 70, -5);
    private static BlockState cube;

    public static class LightData {
        public final float[] br = {9, 9, 9, 9};
        public final int[] lm = {-1, -1, -1, -1};
    }

    public static class RenderBase {
        protected final LightData quadLightData = new LightData();
    }

    public static class Renderer extends RenderBase {}

    public record Quad(BakedQuad of) {
        public void toVanilla(int[] target, int at) {
            System.arraycopy(of.getVertices(), 0, target, at, 32);
        }

        public Direction nominalFace() {
            return of.getDirection();
        }

        public boolean hasShade() {
            return of.isShade();
        }
    }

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

    /** The block with stone above it, and the sky's light where the map says. */
    private record View(Map<BlockPos, Integer> sky) implements BlockAndTintGetter {
        @Override public float getShade(Direction d, boolean shade) { return shade && d == Direction.NORTH ? 0.8F : 1; }
        @Override public LevelLightEngine getLightEngine() { throw new UnsupportedOperationException(); }
        @Override public int getBrightness(LightLayer layer, BlockPos pos) { return layer == LightLayer.SKY ? sky.getOrDefault(pos, 0) : 0; }
        @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) { return -1; }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) {
            return pos.equals(AT) ? cube : pos.equals(AT.above()) ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public int getHeight() { return 384; }
        @Override public int getMinBuildHeight() { return -64; }
    }

    private static final class Written implements VertexConsumer {
        float[] brightness;
        int[] lightmap;

        @Override
        public void putBulkData(PoseStack.Pose pose, BakedQuad quad, float[] br, float red, float green, float blue, float alpha, int[] lm, int overlay, boolean readAlpha) {
            brightness = br.clone();
            lightmap = lm.clone();
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    /** The front of the block, {@code z} deep inside it, its corners in the game's order. */
    private static BakedQuad front(float z) {
        float[][] at = {{1, 1, z}, {1, 0, z}, {0, 0, z}, {0, 1, z}};
        int[] v = new int[32];
        for (int i = 0; i < 4; i++) {
            for (int a = 0; a < 3; a++) v[i * 8 + a] = Float.floatToRawIntBits(at[i][a]);
            v[i * 8 + 7] = (byte) -127 << 16 & 0xFF0000;
        }
        return new BakedQuad(v, -1, Direction.NORTH, null, true, true);
    }

    private static LightData light(BakedQuad face, boolean smooth, View view) throws Throwable {
        var renderer = new Renderer();
        SodiumCornerLight.nextBlock(cube);
        SodiumCornerLight.light(new SodiumCornerLight.Access(Renderer.class, Quad.class), renderer, new Quad(face), smooth, view, cube, AT);
        return renderer.quadLightData;
    }

    @Test
    void anInsetFaceIsLitAsWithoutSodium() throws Throwable {
        for (int sky : new int[] {15, 6}) { // the second time under other light at the same place: nothing is remembered
            View view = new View(Map.of(AT.north(), sky, AT.north().west(), 9, AT, 3));
            Written game = new Written();
            assertTrue(CornerLight1122.draw(List.of(front(0.1F)), true, view, cube, AT, new PoseStack(), game, 0).isEmpty(), "Forge's way, without Sodium");
            LightData got = light(front(0.1F), true, view);
            assertArrayEquals(game.brightness, got.br, 0.0F);
            assertArrayEquals(game.lightmap, got.lm);
            assertTrue(got.lm[0] > 0 && got.br[0] < 1, "there is light, and shade");
            LightData embeddium = embeddium(front(0.1F), true, view);
            assertArrayEquals(game.brightness, embeddium.br, 0.0F);
            assertArrayEquals(game.lightmap, embeddium.lm);
        }
    }

    @Test
    void aFaceOnTheSideOfTheCubeStaysWithSodium() throws Throwable {
        View view = new View(Map.of(AT.north(), 15));
        assertEquals(9, light(front(0), true, view).br[0]);
        assertEquals(9, light(front(0.1F), false, view).br[0], "no smooth lighting: the game's way is the same");
        assertEquals(9, embeddium(front(0), true, view).br[0]);
        assertEquals(9, embeddium(front(0.1F), false, view).br[0]);
    }

    private static LightData embeddium(BakedQuad face, boolean smooth, View view) throws Throwable {
        LightData data = new LightData();
        EmbeddiumCornerLight.nextBlock(cube);
        EmbeddiumCornerLight.light(new EmbeddiumCornerLight.Access(LightData.class), face, data, smooth, view, cube, AT);
        return data;
    }

    /** Embeddium's lighters by name; with NeoForge's own lighting in their place the light is Forge's already. */
    @Test
    void onlyEmbeddiumsOwnTwoLightersAreCorrected() {
        assertEquals(Boolean.TRUE, EmbeddiumCornerLight.smooth("org.embeddedt.embeddium.impl.model.light.smooth.SmoothLightPipeline"));
        assertEquals(Boolean.FALSE, EmbeddiumCornerLight.smooth("org.embeddedt.embeddium.impl.model.light.flat.FlatLightPipeline"));
        assertEquals(null, EmbeddiumCornerLight.smooth("org.embeddedt.embeddium.impl.render.chunk.light.ForgeLightPipeline"));
    }
}
