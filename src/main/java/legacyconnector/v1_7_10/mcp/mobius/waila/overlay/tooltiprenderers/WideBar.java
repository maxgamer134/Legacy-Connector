package legacyconnector.v1_7_10.mcp.mobius.waila.overlay.tooltiprenderers;

import java.awt.Dimension;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaCommonAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaVariableWidthTooltipRenderer;
import legacyconnector.v1_7_10.mcp.mobius.waila.overlay.DisplayUtil;
import legacyconnector.v1_7_10.net.minecraft.client.gui.Gui;

/** A bar over the whole width of the tooltip with a text on it: a dark ground, the filled part, a grey frame. */
abstract class WideBar implements IWailaVariableWidthTooltipRenderer {
    static final int HEIGHT = 12;
    private static final int GROUND_TOP = 0xFF2A2A2A, GROUND_BOTTOM = 0xFF111111, FRAME = 0xFF505050;
    private int width;

    abstract String text(String[] params);

    /** Draws the filled part, whose room is {@code room} wide from x 1 on. */
    abstract void fill(String[] params, int room);

    int textColour(String[] params) {
        return -1;
    }

    @Override
    public Dimension getSize(String[] params, IWailaCommonAccessor accessor) {
        return new Dimension(DisplayUtil.getDisplayWidth(text(params)) + 4, HEIGHT);
    }

    @Override
    public void draw(String[] params, IWailaCommonAccessor accessor) {
        gradient(1, width - 1, GROUND_TOP, GROUND_BOTTOM);
        fill(params, width - 2);
        DisplayUtil.drawThickBeveledBox(0, 0, width, HEIGHT, 1, FRAME, FRAME, -1);
        DisplayUtil.drawString(text(params), 2, 2, textColour(params), true);
    }

    @Override
    public void setMaxLineWidth(int width) {
        this.width = width;
    }

    @Override
    public int getMaxLineWidth() {
        return width;
    }

    /** One colour fading into another from the top of the bar to its bottom. */
    static void gradient(int x1, int x2, int top, int bottom) {
        int rows = HEIGHT - 1;
        if (x2 <= x1) return;
        for (int i = 0; i < rows; i++) Gui.drawRect(x1, i, x2, i + 1, mix(top, bottom, i / (float) rows));
    }

    static int mix(int from, int to, float part) {
        int out = 0;
        for (int shift = 24; shift >= 0; shift -= 8) {
            int a = from >> shift & 0xFF, b = to >> shift & 0xFF;
            out |= (int) (a + (b - a) * part) << shift;
        }
        return out;
    }

    /** The filled pixels of a room for {@code amount} of {@code capacity}, never more than the room. */
    static int filled(int room, double amount, double capacity) {
        double most = Math.max(capacity, amount);
        return most <= 0 ? 0 : (int) (room * (amount / most));
    }
}
