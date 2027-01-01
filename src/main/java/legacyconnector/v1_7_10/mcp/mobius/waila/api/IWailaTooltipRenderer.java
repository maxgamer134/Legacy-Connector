package legacyconnector.v1_7_10.mcp.mobius.waila.api;

import java.awt.Dimension;

/** A piece of a tooltip line that a mod measures and draws itself; a line names it with {@link SpecialChars#getRenderString}. */
public interface IWailaTooltipRenderer {
    Dimension getSize(String[] params, IWailaCommonAccessor accessor);

    /** Draws at (0, 0). */
    void draw(String[] params, IWailaCommonAccessor accessor);
}
