package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer;
import legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** renderItemIntoGUI of 1.7.10 leaves GL_LIGHTING as the caller has it for a block in 3D, switches it off for a flat icon and leaves it on after that one. */
class GuiItemLighting1710Test {
    @BeforeAll
    static void game() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void aBlockKeepsTheCallersLightingAndAFlatIconHasNone() {
        for (boolean before : new boolean[] {false, true}) {
            for (boolean keep : new boolean[] {false, true}) {
                RenderContext.setLighting(before);
                boolean[] lit = new boolean[1];
                RenderItem.mcc$guiLit(keep, () -> lit[0] = RenderContext.isLightingEnabled());
                assertEquals(keep && before, lit[0], "keeps " + keep + ", lighting before " + before);
                assertEquals(keep ? before : true, RenderContext.isLightingEnabled(), "after it: keeps " + keep + ", lighting before " + before);
            }
        }
    }

    private static boolean lightAfter(ItemStack stack, boolean before) {
        RenderContext.setLighting(before);
        RenderItem.drawInGui(stack, 0, 0, false); // no screen: nothing is drawn
        return RenderContext.isLightingEnabled();
    }

    private static void render(ItemStack stack, boolean block, boolean handles) {
        MinecraftForgeClient.registerItemRenderer(stack.getItem(), new IItemRenderer() {
            @Override
            public boolean handleRenderType(ItemStack item, ItemRenderType type) {
                return handles && type == ItemRenderType.INVENTORY;
            }

            @Override
            public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
                return block && helper == ItemRendererHelper.INVENTORY_BLOCK;
            }

            @Override
            public void renderItem(ItemRenderType type, ItemStack item, Object... data) {}
        });
    }

    @Test
    void theLightAfterAStackInASlot() {
        ItemStack flatOwn = new ItemStack(Items.diamond), blockOwn = new ItemStack(Items.coal), heldOnly = new ItemStack(Items.stick);
        render(flatOwn, false, true);
        render(blockOwn, true, true);
        render(heldOnly, true, false);
        for (boolean before : new boolean[] {false, true}) {
            assertTrue(lightAfter(new ItemStack(Items.emerald), before), "a flat icon");
            assertTrue(lightAfter(flatOwn, before), "a renderer without INVENTORY_BLOCK");
            assertTrue(lightAfter(heldOnly, before), "a renderer that leaves the slot to the icon");
            assertEquals(before, lightAfter(blockOwn, before), "a renderer with INVENTORY_BLOCK");
            assertEquals(before, lightAfter(new ItemStack(Blocks.stone), before), "a block in 3D");
        }
    }
}
