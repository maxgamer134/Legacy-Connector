package legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderEnchantmentTable;
import legacyconnector.v1_7_10.net.minecraft.tileentity.*;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.7.10's TileEntityRendererDispatcher made nine renderers, and a tile entity whose class has none is drawn by its parent's. A mod's chest that extends the
 * game's and binds no renderer was not drawn at all without them.
 */
class InheritedTileRenderers1710Test {
    /** A mod's chest standing in a world: its metadata and its neighbours are given. */
    private static class ModChest extends TileEntityChest {
        final int meta;

        ModChest(int meta, int type) {
            super(type);
            this.meta = meta;
        }

        @Override public boolean hasWorldObj() { return true; }
        @Override public Block getBlockType() { return null; }
        @Override public int getBlockMetadata() { return meta; }
        @Override public void checkForAdjacentChests() {}
    }

    private static final class ModEnderChest extends TileEntityEnderChest {
        @Override public boolean hasWorldObj() { return true; }
        @Override public int getBlockMetadata() { return 4; }
    }

    private static final class ModTable extends TileEntityEnchantmentTable {}

    private static final class ModSign extends TileEntitySign {}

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
    private static TileEntitySpecialRenderer client(TileEntitySpecialRenderer asked) throws Exception {
        TileEntitySpecialRenderer made = asked.getClass().getDeclaredConstructor().newInstance();
        made.func_147497_a(TileEntityRendererDispatcher.instance);
        return made instanceof RenderEndPortal ? made : org.kylebeep.legacyconnector.testsupport.ModelCubes.fill(made);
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
        TileEntitySpecialRenderer renderer = client(TileEntityRendererDispatcher.instance.getSpecialRenderer(te));
        RenderContext.beginWorld(new com.mojang.blaze3d.vertex.PoseStack(), buffers, 0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        try {
            renderer.renderTileEntityAt(te, 0, 0, 0, 1.0F);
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

    /** Mesh threads ask at the same time as the render thread; a mod may also hold null in the map, or ask for no class. */
    @Test
    void manyThreadsMayAsk() {
        var dispatcher = new TileEntityRendererDispatcher();
        Class<?>[] tiles = {ModChest.class, ModTable.class, TileEntityChest.class, TileEntityEndPortal.class};
        java.util.stream.IntStream.range(0, 4000).parallel().forEach(i -> org.junit.jupiter.api.Assertions.assertNotNull(dispatcher.getSpecialRendererByClass(tiles[i % tiles.length])));
        assertSame(dispatcher.getSpecialRendererByClass(TileEntityChest.class), dispatcher.getSpecialRendererByClass(ModChest.class));
        dispatcher.mapSpecialRenderers.put(TileEntityFurnace.class, null);
        assertNull(dispatcher.getSpecialRendererByClass(TileEntityFurnace.class));
        assertNull(dispatcher.getSpecialRendererByClass(null));
    }

    @Test
    void theGamesNineAreThere() {
        Map<Class<? extends TileEntity>, Class<?>> want = Map.of(TileEntitySign.class, TileEntitySignRenderer.class,
                TileEntityMobSpawner.class, TileEntityMobSpawnerRenderer.class, TileEntityPiston.class, TileEntityRendererPiston.class,
                TileEntityChest.class, TileEntityChestRenderer.class, TileEntityEnderChest.class, TileEntityEnderChestRenderer.class,
                TileEntityEnchantmentTable.class, RenderEnchantmentTable.class, TileEntityEndPortal.class, RenderEndPortal.class,
                TileEntityBeacon.class, TileEntityBeaconRenderer.class, TileEntitySkull.class, TileEntitySkullRenderer.class);
        want.forEach((tile, renderer) -> assertEquals(renderer, TileEntityRendererDispatcher.instance.getSpecialRendererByClass(tile).getClass(), tile.getName()));
        assertNull(TileEntityRendererDispatcher.instance.getSpecialRendererByClass(TileEntityFurnace.class));
    }

    @Test
    void aModsTileIsDrawnByItsParentsUntilTheModBindsOne() {
        var dispatcher = TileEntityRendererDispatcher.instance;
        assertSame(dispatcher.getSpecialRendererByClass(TileEntityChest.class), dispatcher.getSpecialRendererByClass(ModChest.class));
        assertSame(dispatcher.getSpecialRendererByClass(TileEntitySign.class), dispatcher.getSpecialRendererByClass(ModSign.class));
        var own = new TileEntityChestRenderer() {};
        dispatcher.mapSpecialRenderers.put(BoundChest.class, own);
        try {
            assertSame(own, dispatcher.getSpecialRendererByClass(BoundChest.class));
        } finally {
            dispatcher.mapSpecialRenderers.remove(BoundChest.class);
        }
    }

    @Test
    void aChestFacesByItsMetadata() throws Exception {
        double a = 1 / 16.0, b = 15 / 16.0, h = 14 / 16.0; // the knob sticks out a pixel in front
        box(drawn(new ModChest(2, 0)), a, 0, 0, b, h, b);
        box(drawn(new ModChest(3, 0)), a, 0, a, b, h, 1);
        box(drawn(new ModChest(4, 0)), 0, 0, a, b, h, b);
        box(drawn(new ModChest(5, 0)), a, 0, a, 1, h, b);
    }

    @Test
    void theNorthWestHalfDrawsADoubleChest() throws Exception {
        double a = 1 / 16.0, b = 15 / 16.0, h = 14 / 16.0;
        for (int meta = 2; meta <= 5; meta++) {
            ModChest first = new ModChest(meta, 0), second = new ModChest(meta, 0);
            if (meta < 4) {
                first.adjacentChestXPos = second;
                second.adjacentChestXNeg = first;
            } else {
                first.adjacentChestZPos = second;
                second.adjacentChestZNeg = first;
            }
            switch (meta) {
                case 2 -> box(drawn(first), a, 0, 0, 1 + b, h, b);
                case 3 -> box(drawn(first), a, 0, a, 1 + b, h, 1);
                case 4 -> box(drawn(first), 0, 0, a, b, h, 1 + b);
                default -> box(drawn(first), a, 0, a, 1, h, 1 + b);
            }
            assertNull(drawn(second));
        }
    }

    @Test
    void theLidOpens() throws Exception {
        ModChest chest = new ModChest(3, 0);
        chest.lidAngle = chest.prevLidAngle = 1;
        assertTrue(drawn(chest)[4] > 1.4, "the lid stands up");
        assertEquals(0, TileEntityChestRenderer.mcc$lid(0), 1e-6);
        assertEquals(-Math.PI / 2 * 0.875, TileEntityChestRenderer.mcc$lid(0.5F), 1e-5);
    }

    @Test
    void theTrappedLookGoesBeforeChristmas() {
        assertEquals("textures/entity/chest/normal.png", TileEntityChestRenderer.mcc$texture(true, 0, false).getResourcePath());
        assertEquals("textures/entity/chest/christmas_double.png", TileEntityChestRenderer.mcc$texture(false, 0, true).getResourcePath());
        assertEquals("textures/entity/chest/trapped.png", TileEntityChestRenderer.mcc$texture(true, 1, true).getResourcePath());
        assertEquals("textures/entity/chest/trapped_double.png", TileEntityChestRenderer.mcc$texture(false, 1, false).getResourcePath());
    }

    @Test
    void anEnderChestAndATablesBookAreDrawn() throws Exception {
        ModEnderChest chest = new ModEnderChest();
        box(drawn(chest), 0, 0, 1 / 16.0, 15 / 16.0, 14 / 16.0, 15 / 16.0);
        chest.field_145972_a = chest.prevLidAngle = 1;
        assertTrue(drawn(chest)[4] > 1.4);
        double[] book = drawn(new ModTable());
        assertNotNull(book);
        assertTrue(book[1] > 0.6 && book[4] < 1.3, java.util.Arrays.toString(book));
    }

    @Test
    void anEnderChestCountsItsPlayers() {
        TileEntityEnderChest chest = new TileEntityEnderChest();
        chest.func_145969_a();
        assertEquals(1, chest.field_145973_j);
        chest.func_145970_b();
        assertEquals(0, chest.field_145973_j);
        assertTrue(chest.receiveClientEvent(1, 2));
        assertEquals(2, chest.field_145973_j);
        chest.updateEntity(); // without a world nothing moves
        assertEquals(0, chest.field_145972_a);
    }

    @Test
    void anEndPortalShowsItsTop() throws Exception {
        box(drawn(new TileEntityEndPortal() {}), 0, 0.75, 0, 1, 0.75, 1);
    }
}
