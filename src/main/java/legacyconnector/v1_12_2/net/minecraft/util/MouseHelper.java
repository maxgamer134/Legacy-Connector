package legacyconnector.v1_12_2.net.minecraft.util;

/**
 * 1.12.2's mouse grabber: grabs and releases the cursor through the game's mouse handler; {@link #mouseXYChange} measures the cursor
 * movement since the last call (1.12's deltas: x to the right, y upwards). As in the original the motion is taken with it: the camera does not
 * turn in a frame in which a mod asked.
 */
public class MouseHelper {
    public int deltaX;
    public int deltaY;
    private double mcc$lastX = Double.NaN;
    private double mcc$lastY = Double.NaN;

    public void grabMouseCursor() {
        if (client()) ClientAccess.grab();
    }

    public void ungrabMouseCursor() {
        if (client()) ClientAccess.release();
    }

    public void mouseXYChange() {
        if (!client()) {
            deltaX = 0;
            deltaY = 0;
            return;
        }
        mcc$moved(ClientAccess.x(), ClientAccess.y());
        legacyconnector.v1_7_10.net.minecraft.util.MouseHelper.mcc$polled();
    }

    /** Whole pixels since the last call; the rest is kept for the next. */
    void mcc$moved(double x, double y) {
        if (Double.isNaN(mcc$lastX)) {
            mcc$lastX = x;
            mcc$lastY = y;
        }
        deltaX = (int) (x - mcc$lastX);
        deltaY = (int) (mcc$lastY - y);
        mcc$lastX += deltaX;
        mcc$lastY -= deltaY;
        mcc$readX = deltaX;
        mcc$readY = deltaY;
    }

    private int mcc$readX = Integer.MIN_VALUE;
    private int mcc$readY = Integer.MIN_VALUE;

    /** The game asks a mod's own helper for the motion: false when it says just what the mouse did. */
    public final boolean mcc$ask() {
        mcc$readX = Integer.MIN_VALUE;
        mouseXYChange();
        return deltaX != mcc$readX || deltaY != mcc$readY;
    }

    private static boolean client() {
        return net.neoforged.fml.loading.FMLEnvironment.getDist().isClient();
    }

    /** The game's mouse handler, kept apart so this class verifies on a dedicated server. */
    private static final class ClientAccess {
        private static net.minecraft.client.MouseHandler mouse() {
            return net.minecraft.client.Minecraft.getInstance().mouseHandler;
        }

        static void grab() {
            if (net.minecraft.client.Minecraft.getInstance().screen == null) mouse().grabMouse();
        }

        static void release() {
            mouse().releaseMouse();
        }

        static double x() {
            return mouse().xpos();
        }

        static double y() {
            return mouse().ypos();
        }
    }
}
