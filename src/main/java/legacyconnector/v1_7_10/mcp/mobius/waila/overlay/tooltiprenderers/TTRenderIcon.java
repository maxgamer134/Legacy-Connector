package legacyconnector.v1_7_10.mcp.mobius.waila.overlay.tooltiprenderers;

import java.awt.Dimension;
import java.util.Locale;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaCommonAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaTooltipRenderer;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** The icons a line names by a letter: a heart (a), half a heart (b), an empty one (c), and a bursting bubble for any other. */
public class TTRenderIcon implements IWailaTooltipRenderer {
    private final String type;

    public TTRenderIcon(String type) {
        this.type = type.toLowerCase(Locale.ROOT);
    }

    @Override
    public Dimension getSize(String[] params, IWailaCommonAccessor accessor) {
        return new Dimension(8, 8);
    }

    @Override
    public void draw(String[] params, IWailaCommonAccessor accessor) {
        var graphics = RenderContext.gui();
        if (graphics == null) return;
        for (String sprite : sprites()) graphics.blitSprite(ResourceLocation.withDefaultNamespace("hud/" + sprite), 0, 0, 8, 8);
    }

    private String[] sprites() {
        return switch (type) {
            case "a" -> new String[] {"heart/vehicle_container", "heart/full"};
            case "b" -> new String[] {"heart/vehicle_container", "heart/half"};
            case "c" -> new String[] {"heart/vehicle_container"};
            default -> new String[] {"air_bursting"};
        };
    }
}
