package legacyconnector.v1_7_10.mcp.mobius.waila.overlay.tooltiprenderers;

/** {@code waila.rfenergy}: stored and most energy. */
public class TTRenderRFBar extends WideBar {
    @Override
    String text(String[] params) {
        return TTRenderFluidBar.number(Integer.parseInt(params[0])) + " / " + TTRenderFluidBar.number(Integer.parseInt(params[1])) + " RF";
    }

    @Override
    void fill(String[] params, int room) {
        gradient(1, 1 + filled(room, Integer.parseInt(params[0]), Integer.parseInt(params[1])), 0xFFE02020, 0xFF700808);
    }
}
