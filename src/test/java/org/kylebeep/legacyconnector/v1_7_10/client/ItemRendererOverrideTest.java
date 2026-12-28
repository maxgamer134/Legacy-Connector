package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.ItemRenderer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

/** Verifies {@link ItemRenderer#mcc$isItemToRenderOverridden()} detects reflective overrides of {@code itemToRender}. */
class ItemRendererOverrideTest {
    // the renderer reads the client only on a client dist, so this test runs on the server side. FMLEnvironment.getDist() is copied from FMLLoader
    // once, when FMLEnvironment first loads: set FMLLoader's CLIENT first, as the other tests do, so this test never fixes it at null for later ones.
    private static net.neoforged.api.distmarker.Dist before;

    @org.junit.jupiter.api.BeforeAll
    static void serverSide() throws Exception {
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
        var uf = Unsafe.class.getDeclaredField("theUnsafe");
        uf.setAccessible(true);
        Unsafe u = (Unsafe) uf.get(null);
        var field = net.neoforged.fml.loading.FMLEnvironment.class.getDeclaredField("dist");
        u.putObjectVolatile(u.staticFieldBase(field), u.staticFieldOffset(field), d);
    }

    @Test
    void detectsReflectiveItemToRenderOverride() throws Exception {
        ItemRenderer ir = new ItemRenderer();
        assertFalse(ir.mcc$isItemToRenderOverridden());

        var f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        Unsafe unsafe = (Unsafe) f.get(null);
        ItemStack dummyStack = (ItemStack) unsafe.allocateInstance(ItemStack.class);

        ItemRenderer.class.getField("itemToRender").set(ir, dummyStack);
        assertTrue(ir.mcc$isItemToRenderOverridden());

        ItemRenderer.class.getField("itemToRender").set(ir, null);
        assertFalse(ir.mcc$isItemToRenderOverridden());
    }

    @Test
    void worldExitClearsBothHeldStackSlotsWithoutAClientTick() throws Exception {
        var renderer = new ItemRenderer();
        var stack = org.kylebeep.legacyconnector.Allocated.of(ItemStack.class);
        var last = ItemRenderer.class.getDeclaredField("mcc$lastSyncedItem");
        last.setAccessible(true);
        last.set(renderer, stack);
        renderer.itemToRender = stack;
        renderer.equippedItemSlot = 4;
        renderer.mcc$clearEquipped();
        assertNull(last.get(renderer));
        assertNull(renderer.itemToRender);
        assertEquals(-1, renderer.equippedItemSlot);
    }
}
