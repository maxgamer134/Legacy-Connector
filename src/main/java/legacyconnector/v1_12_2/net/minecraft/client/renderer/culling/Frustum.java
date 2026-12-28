package legacyconnector.v1_12_2.net.minecraft.client.renderer.culling;

import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;

/** 1.12.2 frustum camera: boxes in world coordinates, tested against the clipping helper relative to the camera. */
public class Frustum implements ICamera {
    private final ClippingHelper clippingHelper;
    private double x;
    private double y;
    private double z;

    public Frustum() {
        this(ClippingHelperImpl.getInstance());
    }

    public Frustum(ClippingHelper clippingHelperIn) {
        this.clippingHelper = clippingHelperIn;
    }

    @Override
    public void setPosition(double xIn, double yIn, double zIn) {
        this.x = xIn;
        this.y = yIn;
        this.z = zIn;
    }

    /** World box. 1.12 subtracted the position set, which callers took from the view entity; {@link ClippingHelper} adds that place again. */
    public boolean isBoxInFrustum(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        var origin = org.kylebeep.legacyconnector.v1_12_2.client.WorldFrame1122.origin(net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
        return clippingHelper.isBoxInFrustum(minX - origin.x, minY - origin.y, minZ - origin.z, maxX - origin.x, maxY - origin.y, maxZ - origin.z);
    }

    @Override
    public boolean isBoundingBoxInFrustum(AxisAlignedBB box) {
        return isBoxInFrustum(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }
}
