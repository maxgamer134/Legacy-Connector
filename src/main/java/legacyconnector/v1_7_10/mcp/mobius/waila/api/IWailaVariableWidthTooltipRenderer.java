package legacyconnector.v1_7_10.mcp.mobius.waila.api;

import java.awt.Dimension;

/** A renderer that fills the width of the tooltip (bars): it is told that width before it draws. */
public interface IWailaVariableWidthTooltipRenderer extends IWailaTooltipRenderer {
    @Override
    Dimension getSize(String[] params, IWailaCommonAccessor accessor);

    void setMaxLineWidth(int width);

    int getMaxLineWidth();
}
