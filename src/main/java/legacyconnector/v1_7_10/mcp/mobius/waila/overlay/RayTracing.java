package legacyconnector.v1_7_10.mcp.mobius.waila.overlay;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;

/** What the crosshair is on. */
public class RayTracing {
    private static final RayTracing INSTANCE = new RayTracing();

    private RayTracing() {}

    public static RayTracing instance() {
        return INSTANCE;
    }

    public void fire() {
    }

    public MovingObjectPosition getTarget() {
        return Minecraft.mcc$get$objectMouseOver(Minecraft.getMinecraft());
    }
}
