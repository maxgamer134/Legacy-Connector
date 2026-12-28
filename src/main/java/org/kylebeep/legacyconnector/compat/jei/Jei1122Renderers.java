package org.kylebeep.legacyconnector.compat.jei;

import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** JEI 4's item and fluid renderers drawn by a mod on its own screen (outside a recipe slot), into the legacy GUI drawing in progress. */
public final class Jei1122Renderers {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/JEI1122");
    private static boolean warned;

    private Jei1122Renderers() {}

    /** The stack, its count and its damage bar at a point (JEI 4: the item with its effect, then its overlay). */
    public static void item(int x, int y, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        var gui = RenderContext.gui();
        if (gui == null || stack == null || stack.isEmpty()) return;
        var modern = Stacks1122.toModern(stack);
        gui.item(modern, x, y);
        gui.itemDecorations(net.minecraft.client.Minecraft.getInstance().font, modern, x, y);
    }

    /** The fluid filling the area from the bottom by its share of the capacity: its still sprite, tiled and tinted, as JEI 4 drew it. */
    public static void fluid(int x, int y, int width, int height, int capacityMb, legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack stack) {
        var gui = RenderContext.gui();
        if (gui == null || stack == null || stack.amount <= 0 || width <= 0 || height <= 0) return;
        try {
            var modern = FluidBridge1122.toModern(stack);
            if (modern == null || modern.isEmpty()) return;
            var ext = net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions.of(modern.getFluid());
            var still = ext.getStillTexture(modern);
            if (still == null) return;
            var sprite = net.minecraft.client.Minecraft.getInstance().getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS).apply(still);
            int tint = ext.getTintColor(modern);
            float r = ((tint >> 16) & 0xFF) / 255.0F, g = ((tint >> 8) & 0xFF) / 255.0F, b = (tint & 0xFF) / 255.0F;
            float a = ((tint >>> 24) & 0xFF) / 255.0F;
            if (a == 0.0F) a = 1.0F;
            int fill = (int) Math.min(height, Math.max(1L, (long) stack.amount * height / Math.max(1, capacityMb)));
            gui.enableScissor(x, y + height - fill, x + width, y + height);
            try {
                for (int ty = y + height - 16; ty > y + height - fill - 16; ty -= 16) {
                    for (int tx = x; tx < x + width; tx += 16) gui.blit(tx, ty, 0, 16, 16, sprite, r, g, b, a);
                }
            } finally {
                gui.disableScissor();
            }
        } catch (RuntimeException | LinkageError e) {
            if (!warned) {
                warned = true;
                LOG.warn("A 1.12.2 JEI fluid renderer failed to draw: {}", e.toString());
            }
        }
    }
}
