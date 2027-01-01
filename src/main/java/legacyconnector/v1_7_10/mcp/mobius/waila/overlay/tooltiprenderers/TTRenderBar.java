package legacyconnector.v1_7_10.mcp.mobius.waila.overlay.tooltiprenderers;

import legacyconnector.v1_7_10.mcp.mobius.waila.api.SpecialChars;

/** {@code waila.bar}: text, and optionally the two colours of the fill and how much is filled (0 to 1). */
public class TTRenderBar extends WideBar {
    @Override
    String text(String[] params) {
        return params[0];
    }

    @Override
    void fill(String[] params, int room) {
        int top = 0xFFFFEE55, bottom = 0xFFFFA500;
        if (params.length > 2) {
            try {
                top = Integer.parseInt(params[1]);
                bottom = Integer.parseInt(params[2]);
            } catch (NumberFormatException e) {
                // the colours above
            }
        }
        int width = room;
        if (params.length > 3) {
            try {
                width = (int) (room * Math.max(0.0, Math.min(1.0, Double.parseDouble(params[3]))));
            } catch (NumberFormatException e) {
                // full
            }
        }
        gradient(1, 1 + width, top, bottom);
    }

    public static String create(String text, int topColor, int bottomColor, double progress) {
        return SpecialChars.getRenderString("waila.bar", text, String.valueOf(topColor), String.valueOf(bottomColor), String.valueOf(progress));
    }

    public static String create(String text, int color, double progress) {
        return create(text, color, color, progress);
    }
}
