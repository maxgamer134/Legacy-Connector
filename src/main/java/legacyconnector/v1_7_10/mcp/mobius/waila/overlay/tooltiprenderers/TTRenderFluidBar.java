package legacyconnector.v1_7_10.mcp.mobius.waila.overlay.tooltiprenderers;

import legacyconnector.v1_7_10.mcp.mobius.waila.overlay.DisplayUtil;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.Gui;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;

/** {@code waila.fluid}: a fluid's name, the name to show, the amount and the capacity. */
public class TTRenderFluidBar extends WideBar {
    private static final String EMPTY = "EMPTYFLUID";

    private static boolean empty(String[] params) {
        return params[0].equals(EMPTY) && params[1].equals(EMPTY);
    }

    @Override
    String text(String[] params) {
        String capacity = number(Double.parseDouble(params[3])) + " L";
        return empty(params) ? net.minecraft.client.resources.language.I18n.get("legacyconnector.waila.empty") + " / " + capacity
                : number(Double.parseDouble(params[2])) + " / " + capacity + " " + params[1];
    }

    static String number(double value) {
        return java.text.NumberFormat.getIntegerInstance().format(value);
    }

    @Override
    int textColour(String[] params) {
        return empty(params) ? 0xFFDDDDDD : -1;
    }

    @Override
    void fill(String[] params, int room) {
        if (empty(params)) return;
        Fluid fluid = FluidRegistry.getFluid(params[0]);
        IIcon icon = fluid == null ? null : fluid.getIcon();
        if (icon == null) return;
        int left = filled(room, Double.parseDouble(params[2]), Double.parseDouble(params[3]));
        int colour = fluid.getColor();
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        Tessellator t = Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        t.setColorOpaque(colour >> 16 & 0xFF, colour >> 8 & 0xFF, colour & 0xFF);
        for (int x = 1; left > 0; x += HEIGHT, left -= HEIGHT) {
            int w = Math.min(left, HEIGHT);
            DisplayUtil.drawRect(t, x, 0, 0, w, HEIGHT, icon.getMinU(), icon.getMinV(), icon.getMinU() + (icon.getMaxU() - icon.getMinU()) * w / HEIGHT, icon.getMaxV());
        }
        t.draw();
        // the shine and shade that keep the text readable on every fluid
        Gui.drawRect(1, 0, 1 + room, HEIGHT / 2, 0x20FFFFFF);
        Gui.drawRect(1, HEIGHT / 2, 1 + room, HEIGHT - 1, 0x40000000);
    }
}
