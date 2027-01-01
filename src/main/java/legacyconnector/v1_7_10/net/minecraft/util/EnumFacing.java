package legacyconnector.v1_7_10.net.minecraft.util;

/**
 * The six block faces, in 1.7.10's order (the side numbers legacy code uses everywhere). East and west have each other's names there: side 4 (towards
 * negative x) is EAST in this enum, and nowhere else.
 */
public enum EnumFacing {
    DOWN(0, 1, 0, -1, 0),
    UP(1, 0, 0, 1, 0),
    NORTH(2, 3, 0, 0, -1),
    SOUTH(3, 2, 0, 0, 1),
    EAST(4, 5, -1, 0, 0),
    WEST(5, 4, 1, 0, 0);

    /** By the side number. */
    private static final EnumFacing[] faceList = values();

    private final int order_a;
    private final int order_b;
    private final int frontOffsetX;
    private final int frontOffsetY;
    private final int frontOffsetZ;

    EnumFacing(int index, int opposite, int dx, int dy, int dz) {
        this.order_a = index;
        this.order_b = opposite;
        this.frontOffsetX = dx;
        this.frontOffsetY = dy;
        this.frontOffsetZ = dz;
    }

    public int getIndex() {
        return order_a;
    }

    public int getFrontOffsetX() {
        return frontOffsetX;
    }

    public int getFrontOffsetY() {
        return frontOffsetY;
    }

    public int getFrontOffsetZ() {
        return frontOffsetZ;
    }

    public EnumFacing getOpposite() {
        return values()[order_b];
    }

    public static EnumFacing getFront(int index) {
        return values()[index % values().length];
    }
}
