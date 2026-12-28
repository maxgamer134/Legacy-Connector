package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.ItemRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer;
import legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.7.10's ForgeHooksClient.renderEquippedItem (its bytecode): the held item's renderer runs on a pushed matrix with the flat item's
 * hold applied. A renderer with a hold of its own (many mods' bows) pops that matrix first and pushes one at its end.
 */
class HeldItemMatrix1710Test {
    /** Draws a unit square at the origin; {@code ownHold}: undoes Forge's matrix first, as such bows do. */
    private static final class Square implements IItemRenderer {
        final boolean ownHold;
        final boolean equippedBlock;

        Square(boolean ownHold, boolean equippedBlock) {
            this.ownHold = ownHold;
            this.equippedBlock = equippedBlock;
        }

        @Override
        public boolean handleRenderType(ItemStack item, ItemRenderType type) {
            return type == ItemRenderType.EQUIPPED;
        }

        @Override
        public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
            return equippedBlock && helper == ItemRendererHelper.EQUIPPED_BLOCK;
        }

        @Override
        public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
            assertNull(data[1]);
            if (ownHold) {
                GL11.glPopMatrix();
                GL11.glTranslatef(0, 1, 0);
            }
            Tessellator t = Tessellator.instance;
            t.startDrawingQuads();
            t.addVertexWithUV(0, 0, 0, 0, 0);
            t.addVertexWithUV(1, 0, 0, 1, 0);
            t.addVertexWithUV(1, 1, 0, 1, 1);
            t.addVertexWithUV(0, 1, 0, 0, 1);
            t.draw();
            if (ownHold) GL11.glPushMatrix();
        }
    }

    // the shim's client reads the game directory, and a renderer asks a real client only on a client dist: both are set here, whatever an
    // earlier test of the JVM left (as in FrameRenderers1710Test)
    private static net.neoforged.api.distmarker.Dist before;

    @BeforeAll
    static void game(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        org.kylebeep.legacyconnector.GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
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

    private interface Draw {
        void run(ItemStack stack, IItemRenderer renderer);
    }

    /** The square drawn in a hand at (10, 20, 30), then a second one the caller draws, which the item's matrices must not move. */
    private static RenderContext.Capture inHand(Square renderer, Draw draw) {
        Item item = new Item();
        MinecraftForgeClient.registerItemRenderer(item, renderer);
        RenderContext.Capture capture = RenderContext.beginCapture();
        try {
            GL11.glTranslatef(10, 20, 30);
            GL11.glPushMatrix();
            draw.run(new ItemStack(item), renderer);
            GL11.glPopMatrix();
            new Square(false, false).renderItem(IItemRenderer.ItemRenderType.EQUIPPED, null, null, null);
        } finally {
            RenderContext.endCapture();
            MinecraftForgeClient.registerItemRenderer(item, null);
        }
        assertEquals(2, capture.size());
        corner(capture, 1, 10, 20, 30);
        return capture;
    }

    private static void corner(RenderContext.Capture c, int quad, double x, double y, double z) {
        double[] want = {x, y, z};
        for (int k = 0; k < 3; k++) assertEquals(want[k], c.get(quad, 0, k), 1e-4, "quad " + quad + " value " + k);
    }

    /** What a mob's or a mod's entity renderer calls. */
    private static final Draw ITEM_RENDERER = (stack, renderer) -> new ItemRenderer(null).renderItem(null, stack, 0);
    /** What the modern item renderer's hand draws. */
    private static final Draw HAND = (stack, renderer) -> LegacyItemRenderer.draw(renderer, IItemRenderer.ItemRenderType.EQUIPPED, stack, true, null, null);

    @Test
    void aRendererWithItsOwnHoldStartsFromTheHand() {
        corner(inHand(new Square(true, false), ITEM_RENDERER), 0, 10, 21, 30);
        corner(inHand(new Square(true, false), HAND), 0, 10, 21, 30);
    }

    @Test
    void anotherGetsTheFlatItemsHold() {
        // translate(0,-0.3,0) scale(1.5) rotateY(50) rotateZ(335) translate(-0.9375,-0.0625,0), worked out for the origin
        double z335 = Math.toRadians(335);
        double y50 = Math.toRadians(50);
        double x = -0.9375 * Math.cos(z335) + 0.0625 * Math.sin(z335);
        double y = -0.9375 * Math.sin(z335) - 0.0625 * Math.cos(z335);
        for (Draw draw : new Draw[] {ITEM_RENDERER, HAND}) {
            corner(inHand(new Square(false, false), draw), 0, 10 + 1.5 * x * Math.cos(y50), 20 - 0.3 + 1.5 * y, 30 - 1.5 * x * Math.sin(y50));
        }
    }

    @Test
    void aBlockIsCentredOnTheHand() {
        for (Draw draw : new Draw[] {ITEM_RENDERER, HAND}) corner(inHand(new Square(false, true), draw), 0, 9.5, 19.5, 29.5);
    }
}
