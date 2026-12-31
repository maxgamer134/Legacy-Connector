package legacyconnector.v1_7_10.mcp.mobius.waila.overlay.tooltiprenderers;

import java.awt.Dimension;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaCommonAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaTooltipRenderer;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** {@code waila.health}: hearts in a line, health and most health (in hearts). */
public class TTRenderHealth implements IWailaTooltipRenderer {
    @Override
    public Dimension getSize(String[] params, IWailaCommonAccessor accessor) {
        float line = Float.parseFloat(params[0]);
        float most = Float.parseFloat(params[2]);
        return new Dimension(8 * inLine(line, most), 10 * (int) Math.ceil(most / line) - 2);
    }

    private static int inLine(float line, float most) {
        return (int) Math.min(line, Math.ceil(most));
    }

    @Override
    public void draw(String[] params, IWailaCommonAccessor accessor) {
        float health = Float.parseFloat(params[1]);
        float most = Float.parseFloat(params[2]);
        int inLine = Math.max(1, inLine(Float.parseFloat(params[0]), most));
        var graphics = RenderContext.gui();
        if (graphics == null) return;
        for (int i = 0; i < (int) Math.ceil(most); i++) {
            int x = i % inLine * 8, y = i / inLine * 10;
            graphics.blitSprite(sprite("container"), x, y, 9, 9);
            if (i + 1 <= Math.floor(health)) graphics.blitSprite(sprite("full"), x, y, 9, 9);
            else if (i < health) graphics.blitSprite(sprite("half"), x, y, 9, 9);
        }
    }

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.withDefaultNamespace("hud/heart/" + name);
    }
}
