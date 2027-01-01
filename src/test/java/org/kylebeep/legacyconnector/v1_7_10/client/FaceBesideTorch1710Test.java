package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView;

/** In a chunk a standard block's face beside a torch or lava is lit by the game, smoothly: the light there is no glow of the block. */
class FaceBesideTorch1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** All places but the block's own hold {@code around}, with its light. */
    private static BlockAccessView beside(BlockState around, int blockLight) {
        var getter = (BlockAndTintGetter) java.lang.reflect.Proxy.newProxyInstance(BlockAndTintGetter.class.getClassLoader(), new Class<?>[] {BlockAndTintGetter.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> args[0].equals(BlockPos.ZERO) ? Blocks.STONE.defaultBlockState() : around;
                    case "getFluidState" -> around.getFluidState();
                    case "getBrightness" -> args[0] == LightLayer.SKY || args[1].equals(BlockPos.ZERO) ? 0 : blockLight;
                    case "getHeight" -> 384;
                    case "getMinBuildHeight" -> -64;
                    default -> null;
                });
        return BlockAccessView.shifted(getter, 0, 0);
    }

    private static final IIcon ICON = new IIcon() {
        public int getIconWidth() { return 16; }
        public int getIconHeight() { return 16; }
        public float getMinU() { return 0; }
        public float getMaxU() { return 1; }
        public float getInterpolatedU(double u) { return (float) u / 16; }
        public float getMinV() { return 0; }
        public float getMaxV() { return 1; }
        public float getInterpolatedV(double v) { return (float) v / 16; }
        public String getIconName() { return "test:plain"; }
    };

    private static class Plain extends Block {
        Plain() {
            super(Material.rock);
        }

        @Override
        public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
            return ICON;
        }
    }

    private static List<BakedQuad> baked(Block block, BlockAccessView world, boolean glowOnTop) {
        var renderer = new RenderBlocks(world);
        renderer.setRenderAllFaces(true);
        renderer.setRenderBounds(0, 0, 0, 1, 1, 1);
        Tessellator t = Tessellator.mcc$get$instance();
        BlockAccessView.mcc$clearWorldLights();
        RenderContext.Capture capture = RenderContext.beginCapture();
        try {
            t.startDrawingQuads();
            renderer.renderStandardBlockWithColorMultiplier(block, 0, 0, 0, 1, 1, 1);
            if (glowOnTop) {
                t.setBrightness(240);
                renderer.renderFaceYPos(block, 0, 0, 0, ICON);
            }
            t.draw();
        } finally {
            t.mcc$reset();
            RenderContext.endCapture();
        }
        return IsbrhQuads.bake(capture, 0, 0, 0, null);
    }

    private static int light(BakedQuad quad) {
        return quad.getVertices()[6];
    }

    @Test
    void aFaceBesideATorchIsLeftToTheGame() {
        var quads = baked(new Plain(), beside(Blocks.TORCH.defaultBlockState(), 14), false);
        assertEquals(6, quads.size());
        for (var quad : quads) assertEquals(0, light(quad), "beside a torch, " + quad.getDirection());
    }

    @Test
    void aFaceBesideLavaIsLeftToTheGameAndAGlowDrawnOverItIsNot() {
        var quads = baked(new Plain(), beside(Blocks.LAVA.defaultBlockState(), 15), true);
        assertEquals(7, quads.size());
        for (var quad : quads.subList(0, 6)) assertEquals(0, light(quad), "beside lava, " + quad.getDirection());
        assertEquals(240, light(quads.get(6)), "the glow");
    }

    /** A cube that answers {@code light} for each of its faces. */
    private static Block answering(java.util.function.IntUnaryOperator light) {
        return new Plain() {
            @Override
            public int getMixedBrightnessForBlock(IBlockAccess world, int x, int y, int z) {
                return light.applyAsInt(super.getMixedBrightnessForBlock(world, x, y, z));
            }
        };
    }

    /** 1.7.10 drew a cube that answers no light, or a dim one, with that alone, also beside a torch. */
    @Test
    void aBlockThatAnswersADimmerLightKeepsIt() {
        for (int own : new int[] {0, 5 << 4, 11 << 4}) {
            var quads = baked(answering(world -> own), beside(Blocks.TORCH.defaultBlockState(), 14), false);
            assertEquals(6, quads.size());
            for (var quad : quads) assertEquals(OwnLight.of(own), light(quad), own + " " + quad.getDirection());
        }
    }

    @Test
    void aBlockThatAnswersTheWorldsLightIsLeftToTheGame() {
        for (int around : new int[] {0, 5, 14}) {
            var quads = baked(answering(world -> world), beside(Blocks.TORCH.defaultBlockState(), around), false);
            assertEquals(6, quads.size());
            for (var quad : quads) assertEquals(0, light(quad), around + " " + quad.getDirection());
        }
    }

    @Test
    void aBlockThatAnswersABrighterLightGlows() {
        Block glowing = answering(world -> 240);
        var quads = baked(glowing, beside(Blocks.TORCH.defaultBlockState(), 14), false);
        assertEquals(6, quads.size());
        for (var quad : quads) assertEquals(240, light(quad), "" + quad.getDirection());
    }
}
