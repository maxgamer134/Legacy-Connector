package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderSnowball;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** RenderSnowball of 1.7.10 (its bytecode): the icon as one face half a block wide, turned to the viewer, whatever model the item has. */
class ThrownIconFaces1710Test {
    /** An item no model or registration exists for: only its icon. */
    private static final class IconOnly extends Item {
        IIcon icon = new Corner();

        @Override
        public IIcon getIconFromDamage(int damage) {
            return icon;
        }
    }

    private static final class Corner extends TextureAtlasSprite {
        Corner() {
            super("test");
        }

        @Override
        public float getMinU() {
            return 0.25F;
        }

        @Override
        public float getMaxU() {
            return 0.5F;
        }

        @Override
        public float getMinV() {
            return 0.125F;
        }

        @Override
        public float getMaxV() {
            return 0.375F;
        }
    }

    // the shim's client reads the game directory, and a renderer asks a real client only on a client dist: both are set here, whatever an
    // earlier test of the JVM left (as in FrameRenderers1710Test)
    private static net.neoforged.api.distmarker.Dist before;

    @BeforeAll
    static void game(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        org.kylebeep.legacyconnector.GameForTests.boot();
        var loaderDist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        loaderDist.setAccessible(true);
        if (loaderDist.get(null) == null) loaderDist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        before = net.neoforged.fml.loading.FMLEnvironment.getDist();
        setEnvironmentDist(net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
    }

    @org.junit.jupiter.api.AfterAll
    static void restoreSide() throws Exception {
        setEnvironmentDist(before);
    }

    @SuppressWarnings("removal")
    private static void setEnvironmentDist(net.neoforged.api.distmarker.Dist d) throws Exception {
        var uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        uf.setAccessible(true);
        sun.misc.Unsafe u = (sun.misc.Unsafe) uf.get(null);
        var field = net.neoforged.fml.loading.FMLEnvironment.class.getDeclaredField("dist");
        u.putObjectVolatile(u.staticFieldBase(field), u.staticFieldOffset(field), d);
    }

    @AfterEach
    void look() {
        RenderManager.instance.playerViewY = 0;
        RenderManager.instance.playerViewX = 0;
    }

    private static RenderContext.Capture draw(Render renderer) {
        RenderContext.Capture capture = RenderContext.beginCapture();
        try {
            renderer.doRender(null, 10, 20, 30, 0, 0);
        } finally {
            RenderContext.endCapture();
        }
        return capture;
    }

    private static void corner(RenderContext.Capture c, int i, double x, double y, double z, double u, double v) {
        double[] want = {x, y, z, u, v};
        for (int k = 0; k < want.length; k++) assertEquals(want[k], c.get(0, i, k), 1e-5, "corner " + i + " value " + k);
    }

    @Test
    void theIconIsOneFaceHalfABlockWide() {
        // a viewer looking south (yaw 0) stands north of it and sees +x on the left
        RenderContext.Capture c = draw(new RenderSnowball(new IconOnly()));
        assertEquals(1, c.size());
        corner(c, 0, 10.25, 19.875, 30, 0.25, 0.375);
        corner(c, 1, 9.75, 19.875, 30, 0.5, 0.375);
        corner(c, 2, 9.75, 20.375, 30, 0.5, 0.125);
        corner(c, 3, 10.25, 20.375, 30, 0.25, 0.125);
    }

    @Test
    void itTurnsWithTheViewer() {
        RenderManager.instance.playerViewY = 180;
        RenderContext.Capture c = draw(new RenderSnowball(new IconOnly()));
        corner(c, 0, 9.75, 19.875, 30, 0.25, 0.375);
        corner(c, 1, 10.25, 19.875, 30, 0.5, 0.375);
        RenderManager.instance.playerViewX = 90; // straight down: the picture's top points away from the viewer's feet
        c = draw(new RenderSnowball(new IconOnly()));
        for (int i = 0; i < 4; i++) assertEquals(20, c.get(0, i, 1), 1e-5);
        assertTrue(c.get(0, 3, 2) < c.get(0, 0, 2));
    }

    @Test
    void anItemWithoutAnIconDrawsNothing() {
        IconOnly item = new IconOnly();
        item.icon = null;
        assertEquals(0, draw(new RenderSnowball(item)).size());
    }
}
