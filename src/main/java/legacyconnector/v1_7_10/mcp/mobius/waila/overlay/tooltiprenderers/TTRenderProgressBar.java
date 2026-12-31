package legacyconnector.v1_7_10.mcp.mobius.waila.overlay.tooltiprenderers;

import java.awt.Dimension;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaCommonAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaTooltipRenderer;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.SpecialChars;
import legacyconnector.v1_7_10.mcp.mobius.waila.overlay.DisplayUtil;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;

/** {@code waila.progress}: how far of how much, as the arrow of a furnace. */
public class TTRenderProgressBar implements IWailaTooltipRenderer {
    @Override
    public Dimension getSize(String[] params, IWailaCommonAccessor accessor) {
        return new Dimension(32, 16);
    }

    @Override
    public void draw(String[] params, IWailaCommonAccessor accessor) {
        int now = Integer.parseInt(params[0]);
        int most = Integer.parseInt(params[1]);
        Minecraft.getMinecraft().getTextureManager().bindTexture(new ResourceLocation("textures/gui/container/furnace.png"));
        DisplayUtil.drawTexturedModalRect(4, 0, 79, 34, 24, 16, 24, 16);
        int width = most <= 0 ? 0 : Math.min(24, now * 24 / most + 1);
        DisplayUtil.drawTexturedModalRect(4, 0, 176, 14, width, 16, width, 16);
    }

    public static String create(int now, int most) {
        return SpecialChars.getRenderString("waila.progress", String.valueOf(now), String.valueOf(most));
    }
}
