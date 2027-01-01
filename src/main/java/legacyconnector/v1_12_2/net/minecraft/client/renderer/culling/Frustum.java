package legacyconnector.v1_12_2.net.minecraft.client.renderer.culling;

import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;

/** 1.12.2 frustum camera: a box is tested against the clipping helper less the position set (a mod may count both from a corner of its own). */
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

    public boolean isBoxInFrustum(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        return clippingHelper.isBoxInFrustum(minX - x, minY - y, minZ - z, maxX - x, maxY - y, maxZ - z);
    }

    @Override
    public boolean isBoundingBoxInFrustum(AxisAlignedBB box) {
        return isBoxInFrustum(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }
}
