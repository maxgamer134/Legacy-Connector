package legacyconnector.v1_7_10.mcp.mobius.waila.overlay.tooltiprenderers;

import java.awt.Dimension;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaCommonAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaTooltipRenderer;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.SpecialChars;
import legacyconnector.v1_7_10.mcp.mobius.waila.overlay.DisplayUtil;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderHelper;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;

/** {@code waila.stack}: 0 for a block or 1 for an item, its registry name, amount, metadata and whether it is drawn at half size. */
public class TTRenderStack implements IWailaTooltipRenderer {
    private static boolean small(String[] params) {
        return params.length > 4 && Boolean.parseBoolean(params[4]);
    }

    @Override
    public Dimension getSize(String[] params, IWailaCommonAccessor accessor) {
        return small(params) ? new Dimension(10, 8) : new Dimension(16, 16);
    }

    @Override
    public void draw(String[] params, IWailaCommonAccessor accessor) {
        int amount = Integer.parseInt(params[2]);
        int meta = Integer.parseInt(params[3]);
        ItemStack stack = null;
        if (params[0].equals("0") && Block.blockRegistry.getObject(params[1]) instanceof Block block) stack = new ItemStack(block, amount, meta);
        else if (params[0].equals("1") && Item.itemRegistry.getObject(params[1]) instanceof Item item) stack = new ItemStack(item, amount, meta);
        RenderHelper.enableGUIStandardItemLighting();
        if (small(params)) {
            GL11.glPushMatrix();
            GL11.glScaled(0.5, 0.5, 1.0);
            DisplayUtil.renderStack(0, -1, stack);
            GL11.glPopMatrix();
        } else {
            DisplayUtil.renderStack(0, 0, stack);
        }
        RenderHelper.disableStandardItemLighting();
    }

    public static String create(ItemStack stack, int amount, boolean small) {
        return SpecialChars.getRenderString("waila.stack", "1", String.valueOf(Item.itemRegistry.getNameForObject(stack.getItem())), String.valueOf(amount),
                String.valueOf(stack.getItemDamage()), String.valueOf(small));
    }

    public static String create(ItemStack stack, boolean small) {
        return create(stack, 1, small);
    }

    public static String create(ItemStack stack) {
        return create(stack, false);
    }

    public static String create(ItemStack stack, int amount) {
        return create(stack, amount, false);
    }
}
