package legacyconnector.v1_7_10.mcp.mobius.waila.overlay.tooltiprenderers;

import java.util.Map;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaTooltipRenderer;

/** The renderers Waila itself had, by name. Made when a tooltip first names one: servers have none. */
public final class BuiltIn {
    private static final Map<String, IWailaTooltipRenderer> ALL = Map.of("waila.health", new TTRenderHealth(), "waila.stack", new TTRenderStack(),
            "waila.bar", new TTRenderBar(), "waila.progress", new TTRenderProgressBar(), "waila.fluid", new TTRenderFluidBar(), "waila.rfenergy", new TTRenderRFBar());

    private BuiltIn() {}

    public static IWailaTooltipRenderer named(String name) {
        return ALL.get(name);
    }
}
