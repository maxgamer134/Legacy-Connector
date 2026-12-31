package legacyconnector.v1_7_10.codechicken.lib.raytracer;

import java.util.List;
import legacyconnector.v1_7_10.codechicken.lib.vec.BlockCoord;
import legacyconnector.v1_7_10.codechicken.lib.vec.Cuboid6;
import legacyconnector.v1_7_10.codechicken.lib.vec.Vector3;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** CodeChickenLib's ray tracer: against a list of boxes (multipart blocks) and against the world from a player's eyes. */
public class RayTracer {
    private static final ThreadLocal<RayTracer> INSTANCE = ThreadLocal.withInitial(RayTracer::new);

    private double s_dist;
    private int s_side;
    private Vector3 s_vec = new Vector3();
    private IndexedCuboid6 c_cuboid;

    public static RayTracer instance() {
        return INSTANCE.get();
    }

    private void traceSide(int side, Vector3 start, Vector3 end, double a0, double a1, double b0, double b1, double c, int axis) {
        // axis: 0 = x plane, 1 = y plane, 2 = z plane; (a, b) are the other two coordinates
        double sc = axis == 0 ? start.x : axis == 1 ? start.y : start.z;
        double ec = axis == 0 ? end.x : axis == 1 ? end.y : end.z;
        double d = ec - sc;
        if (d == 0) return;
        double t = (c - sc) / d;
        if (t < 0 || t > 1) return;
        double x = start.x + (end.x - start.x) * t;
        double y = start.y + (end.y - start.y) * t;
        double z = start.z + (end.z - start.z) * t;
        double a = axis == 0 ? y : axis == 1 ? x : x;
        double b = axis == 0 ? z : axis == 1 ? z : y;
        if (a < a0 - 1E-9 || a > a1 + 1E-9 || b < b0 - 1E-9 || b > b1 + 1E-9) return;
        double dist = t * t * start.copy().sub(end).magSquared();
        if (dist < s_dist) {
            s_dist = dist;
            s_side = side;
            s_vec.set(x, y, z);
        }
    }

    /** Where the segment enters the box, without a kind or block position; null when it misses. */
    public MovingObjectPosition rayTraceCuboid(Vector3 start, Vector3 end, Cuboid6 cuboid) {
        s_dist = Double.MAX_VALUE;
        s_side = -1;
        Vector3 min = cuboid.min;
        Vector3 max = cuboid.max;
        traceSide(0, start, end, min.x, max.x, min.z, max.z, min.y, 1);
        traceSide(1, start, end, min.x, max.x, min.z, max.z, max.y, 1);
        traceSide(2, start, end, min.x, max.x, min.y, max.y, min.z, 2);
        traceSide(3, start, end, min.x, max.x, min.y, max.y, max.z, 2);
        traceSide(4, start, end, min.y, max.y, min.z, max.z, min.x, 0);
        traceSide(5, start, end, min.y, max.y, min.z, max.z, max.x, 0);
        if (s_side < 0) return null;
        MovingObjectPosition hit = new MovingObjectPosition(0, 0, 0, s_side, s_vec.toVec3D());
        hit.typeOfHit = null;
        return hit;
    }

    /** The nearest hit of the boxes, an {@link ExtendedMOP} with the box's data and the square of the distance. */
    public MovingObjectPosition rayTraceCuboids(Vector3 start, Vector3 end, List<IndexedCuboid6> cuboids) {
        c_cuboid = null;
        ExtendedMOP closest = null;
        for (IndexedCuboid6 cuboid : cuboids) {
            MovingObjectPosition hit = rayTraceCuboid(start, end, cuboid);
            if (hit == null || closest != null && s_dist >= closest.dist) continue;
            closest = new ExtendedMOP(hit, cuboid.data, s_dist);
            c_cuboid = cuboid;
        }
        return closest;
    }

    /**
     * The same for the boxes of a block, which are given at their place in the world: the hit names the block, and the block's bounds become those of
     * the box that was hit (the outline is drawn from them).
     */
    public MovingObjectPosition rayTraceCuboids(Vector3 start, Vector3 end, List<IndexedCuboid6> cuboids, BlockCoord pos, Block block) {
        MovingObjectPosition hit = rayTraceCuboids(start, end, cuboids);
        if (hit == null) return null;
        hit.typeOfHit = MovingObjectPosition.MovingObjectType.BLOCK;
        hit.blockX = pos.x;
        hit.blockY = pos.y;
        hit.blockZ = pos.z;
        if (block != null) c_cuboid.sub(new Vector3(pos)).setBlockBounds(block);
        return hit;
    }

    /** The point a player's eyes are at. */
    public static Vec3 getCorrectedHeadVec(EntityPlayer player) {
        Vector3 v = Vector3.fromEntity(player);
        v.y += player.getEyeHeight();
        return v.toVec3D();
    }

    public static Vec3 getStartVec(EntityPlayer player) {
        return getCorrectedHeadVec(player);
    }

    public static Vec3 getEndVec(EntityPlayer player) {
        return endVec(player, getBlockReachDistance(player));
    }

    private static Vec3 endVec(EntityPlayer player, double reach) {
        Vec3 look = player.getLook(1.0F);
        return getCorrectedHeadVec(player).addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
    }

    public static double getBlockReachDistance(EntityPlayer player) {
        // the server's manager, the client's controller
        return player instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP
                ? legacyconnector.v1_7_10.net.minecraft.item.Item.mcc$reach(player) : player.mcc$player().blockInteractionRange();
    }

    /** The block at (x, y, z) traced from the player's eyes along the look, with the block's own ray trace (its parts, its bounds). */
    public static MovingObjectPosition retraceBlock(World world, EntityPlayer player, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        return block.collisionRayTrace(world, x, y, z, getStartVec(player), getEndVec(player));
    }

    /** What the player is looking at, in the world (liquids included), as the block the cursor points to. */
    public static MovingObjectPosition reTrace(World world, EntityPlayer player) {
        return reTrace(world, player, getBlockReachDistance(player));
    }

    public static MovingObjectPosition reTrace(World world, EntityPlayer player, double reach) {
        return world.rayTraceBlocks(getStartVec(player), endVec(player, reach), true, false, true);
    }
}
