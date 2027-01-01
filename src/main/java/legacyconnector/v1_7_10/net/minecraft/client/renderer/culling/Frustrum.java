package legacyconnector.v1_7_10.net.minecraft.client.renderer.culling;

import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;

/**
 * The camera frustum. Its planes are relative to the viewer, so a box is tested less the position set. A mod that draws a structure of its own sets the
 * viewer's place counted from the structure's corner and asks with boxes counted from there too.
 */
public class Frustrum implements ICamera {
    private ClippingHelper clippingHelper = ClippingHelperImpl.getInstance();
    public double xPosition;
    public double yPosition;
    public double zPosition;

    @Override
    public void setPosition(double x, double y, double z) {
        this.xPosition = x;
        this.yPosition = y;
        this.zPosition = z;
    }

    @Override
    public boolean isBoundingBoxInFrustum(AxisAlignedBB box) {
        return isBoxInFrustum(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    public boolean isBoxInFrustum(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        double size = maxX - minX + (maxY - minY) + (maxZ - minZ);
        if (Double.isInfinite(size) || Double.isNaN(size)) return true; // TileEntity.INFINITE_EXTENT_AABB
        return clippingHelper.isBoxInFrustum(minX - xPosition, minY - yPosition, minZ - zPosition, maxX - xPosition, maxY - yPosition, maxZ - zPosition);
    }
}
