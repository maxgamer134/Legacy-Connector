package legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor;
import legacyconnector.v1_12_2.net.minecraft.tileentity.*;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** The renderers 1.12.2's dispatcher made for the game's tile entities, which also draw a mod's that extends one of them and binds none. */
class InheritedTileRenderers1122Test {
    private static final class ModChest extends TileEntityChest {}

    private static final class ModEnderChest extends TileEntityEnderChest {
        @Override public boolean hasWorld() { return true; }
        @Override public int getBlockMetadata() { return 5; }
    }

    private static final class ModBed extends TileEntityBed {}

    private static final class ModGateway extends TileEntityEndGateway {}

    private static final class BoundChest extends TileEntityChest {}

    private static net.neoforged.api.distmarker.Dist before;

    // a renderer asks a real client only on a client dist: the side is set here, whatever an earlier test of the JVM left
    @BeforeAll
    static void game(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        org.kylebeep.legacyconnector.GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var loaderDist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        loaderDist.setAccessible(true);
        if (loaderDist.get(null) == null) loaderDist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        before = net.neoforged.fml.loading.FMLEnvironment.getDist();
        side(net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
    }

    @AfterAll
    static void restoreSide() throws Exception {
        side(before);
    }

    @SuppressWarnings("removal")
    private static void side(net.neoforged.api.distmarker.Dist d) throws Exception {
        var uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        uf.setAccessible(true);
        sun.misc.Unsafe u = (sun.misc.Unsafe) uf.get(null);
        var field = net.neoforged.fml.loading.FMLEnvironment.class.getDeclaredField("dist");
        u.putObjectVolatile(u.staticFieldBase(field), u.staticFieldOffset(field), d);
    }

    /** A new renderer of the same class, its boxes drawable: they get their cubes on a client only, and this test runs as a server. */
    private static TileEntitySpecialRenderer<TileEntity> client(TileEntitySpecialRenderer<?> asked) throws Exception {
        @SuppressWarnings("unchecked") TileEntitySpecialRenderer<TileEntity> made = (TileEntitySpecialRenderer<TileEntity>) (asked instanceof TileEntityShulkerBoxRenderer
                ? new TileEntityShulkerBoxRenderer(new legacyconnector.v1_12_2.net.minecraft.client.model.ModelShulker()) : asked.getClass().getDeclaredConstructor().newInstance());
        made.setRendererDispatcher(TileEntityRendererDispatcher.instance);
        return asked instanceof TileEntityEndPortalRenderer ? made : org.kylebeep.legacyconnector.testsupport.ModelCubes.fill(made);
    }

    /** What the dispatcher draws for the tile entity at the origin: minX, minY, minZ, maxX, maxY, maxZ; null for nothing. */
    private static double[] drawn(TileEntity te) throws Exception {
        double[] box = {9, 9, 9, -9, -9, -9};
        var buffers = new net.minecraft.client.renderer.MultiBufferSource() {
            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer getBuffer(net.minecraft.client.renderer.rendertype.RenderType type) {
                return new Bounds(box);
            }
        };
        TileEntitySpecialRenderer<TileEntity> renderer = client(TileEntityRendererDispatcher.instance.getRenderer(te.getClass()));
        RenderContext.beginWorld(new com.mojang.blaze3d.vertex.PoseStack(), buffers, 0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        try {
            renderer.render(te, 0, 0, 0, 1.0F, -1, 1.0F);
        } finally {
            RenderContext.end();
        }
        return box[0] > box[3] ? null : box;
    }

    /** Keeps how far the vertices reach. */
    private record Bounds(double[] box) implements com.mojang.blaze3d.vertex.VertexConsumer {
        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) {
            float[] at = {x, y, z};
            for (int k = 0; k < 3; k++) {
                box[k] = Math.min(box[k], at[k]);
                box[k + 3] = Math.max(box[k + 3], at[k]);
            }
            return this;
        }

        @Override public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u, float v) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u, int v) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u, int v) { return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    private static void box(double[] got, double... want) {
        assertNotNull(got, "nothing was drawn");
        assertArrayEquals(want, got, 1e-4, java.util.Arrays.toString(got));
    }

    @Test
    void theGamesAreThere() {
        Map<Class<? extends TileEntity>, Class<?>> want = new java.util.HashMap<>();
        want.put(TileEntitySign.class, TileEntitySignRenderer.class);
        want.put(TileEntityMobSpawner.class, TileEntityMobSpawnerRenderer.class);
        want.put(TileEntityChest.class, TileEntityChestRenderer.class);
        want.put(TileEntityEnderChest.class, TileEntityEnderChestRenderer.class);
        want.put(TileEntityEnchantmentTable.class, TileEntityEnchantmentTableRenderer.class);
        want.put(TileEntityEndPortal.class, TileEntityEndPortalRenderer.class);
        want.put(TileEntityEndGateway.class, TileEntityEndGatewayRenderer.class);
        want.put(TileEntityBeacon.class, TileEntityBeaconRenderer.class);
        want.put(TileEntitySkull.class, TileEntitySkullRenderer.class);
        want.put(TileEntityBanner.class, TileEntityBannerRenderer.class);
        want.put(TileEntityShulkerBox.class, TileEntityShulkerBoxRenderer.class);
        want.put(TileEntityBed.class, TileEntityBedRenderer.class);
        want.put(ModChest.class, TileEntityChestRenderer.class);
        want.put(ModGateway.class, TileEntityEndGatewayRenderer.class); // the nearest parent, not the portal's
        want.forEach((tile, renderer) -> assertEquals(renderer, TileEntityRendererDispatcher.instance.getRenderer(tile).getClass(), tile.getName()));
        assertNull(TileEntityRendererDispatcher.instance.getRenderer(TileEntityFurnace.class));
    }

    @Test
    void aModsOwnRendererWins() {
        var own = new TileEntityChestRenderer() {};
        TileEntityRendererDispatcher.instance.mcc$register(BoundChest.class, own);
        assertSame(own, TileEntityRendererDispatcher.instance.getRenderer(BoundChest.class));
    }

    @Test
    void chestsAreDrawnWithTheirLids() throws Exception {
        double a = 1 / 16.0, b = 15 / 16.0, h = 14 / 16.0;
        ModChest chest = new ModChest();
        box(drawn(chest), a, 0, a, b, h, 1);
        chest.lidAngle = chest.prevLidAngle = 1;
        assertTrue(drawn(chest)[4] > 1.4);
        ModEnderChest ender = new ModEnderChest();
        box(drawn(ender), a, 0, a, 1, h, b);
        assertNotNull(drawn(new TileEntityEnchantmentTable()));
    }

    @Test
    void aBedWithoutAWorldIsDrawnWhole() throws Exception {
        double[] bed = drawn(new ModBed());
        assertNotNull(bed);
        assertEquals(1, bed[3] - bed[0], 1e-4);
        assertEquals(2, bed[5] - bed[2], 1e-4, java.util.Arrays.toString(bed));
        assertEquals(9 / 16.0, bed[4], 1e-4);
    }

    @Test
    void aShulkerBoxOpensInTenTicks() throws Exception {
        TileEntityShulkerBox box = new TileEntityShulkerBox(EnumDyeColor.RED);
        assertSame(EnumDyeColor.RED, box.getColor());
        double[] shut = drawn(box);
        assertNotNull(shut);
        assertEquals(0, shut[1], 0.01, java.util.Arrays.toString(shut));
        assertEquals(1, shut[4], 0.01, java.util.Arrays.toString(shut));
        box.receiveClientEvent(1, 1);
        for (int i = 0; i < 11; i++) box.update();
        assertSame(TileEntityShulkerBox.AnimationStatus.OPENED, box.getAnimationStatus());
        assertEquals(1.5, drawn(box)[4], 0.01);
        box.receiveClientEvent(1, 0);
        for (int i = 0; i < 11; i++) box.update();
        assertSame(TileEntityShulkerBox.AnimationStatus.CLOSED, box.getAnimationStatus());
    }

    @Test
    void aPortalShowsItsTopAndAGatewayTheFacesItSays() throws Exception {
        box(drawn(new TileEntityEndPortal() {}), 0, 0.75, 0, 1, 0.75, 1);
        box(drawn(new TileEntityEndGateway() {
            @Override
            public boolean shouldRenderFace(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
                return true;
            }
        }), 0, 0, 0, 1, 1, 1);
    }
}
