package legacyconnector.v1_7_10.mcp.mobius.waila.overlay;

/** The colours and place of Waila's overlay, at Waila's defaults: Jade draws the overlay by its own settings. */
public class OverlayConfig {
    public static int posX = 5000;
    public static int posY = 100;
    public static int alpha = (int) (80 / 100.0F * 255.0F) << 24;
    public static int bgcolor = alpha + 0x100010;
    public static int gradient1 = alpha + 0x5000FF;
    public static int gradient2 = alpha + 0x28007F;
    public static int fontcolor = 0xA0A0A0;
    public static float scale = 1.0F;

    public static void updateColors() {
    }
}
