package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A standard block's faces take the world's light, not the brightness its renderer set for the glow layer drawn before them. */
class StandardBlockLight1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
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

    /** What stands everywhere in the dark world the renderer is given. */
    private static final Block STONE = new Block(Material.rock) {};

    /** The light "at" a place names the place: block light 1 at the block itself, 2 at any neighbour. */
    private static Block litBlock() {
        return new Block(Material.rock) {
            @Override
            public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
                return ICON;
            }

            @Override
            public int getMixedBrightnessForBlock(IBlockAccess world, int x, int y, int z) {
                return x == 0 && y == 0 && z == 0 ? 1 << 4 : 2 << 4;
            }
        };
    }

    private static RenderContext.Capture drawAfterGlow(double top) {
        var access = (IBlockAccess) java.lang.reflect.Proxy.newProxyInstance(IBlockAccess.class.getClassLoader(),
                new Class<?>[] {IBlockAccess.class}, (proxy, method, args) -> method.getReturnType() == Block.class ? STONE : method.getReturnType() == int.class ? (Object) 0 : null);
        var renderer = new RenderBlocks(access);
        renderer.setRenderAllFaces(true);
        renderer.setRenderBounds(0, 0, 0, 1, top, 1);
        Tessellator t = Tessellator.mcc$get$instance();
        RenderContext.Capture capture = RenderContext.beginCapture();
        try {
            t.startDrawingQuads();
            t.setBrightness(240);
            renderer.renderStandardBlockWithColorMultiplier(litBlock(), 0, 0, 0, 1, 1, 1);
            t.draw();
        } finally {
            t.mcc$reset();
            RenderContext.endCapture();
        }
        return capture;
    }

    @Test
    void theRenderersGlowDoesNotStayOnTheBlock() {
        var capture = drawAfterGlow(1);
        for (int q = 0; q < 6; q++) assertEquals(2 << 4, (int) capture.get(q, 0, 6), "light of face " + q);
    }

    @Test
    void aFaceInsideTheBlockTakesTheLightOfItsOwnPlace() {
        var capture = drawAfterGlow(0.5);
        assertEquals(1 << 4, (int) capture.get(1, 0, 6), "the top, inside the block");
        assertEquals(2 << 4, (int) capture.get(0, 0, 6), "the bottom, on the block's side");
    }
}
