package legacyconnector.v1_12_2.net.minecraft.entity.ai;

import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** Random spots accepted by the legacy navigator and scored by the creature's own path-weight callback. */
public class RandomPositionGenerator {
    public static Vec3d findRandomTarget(EntityCreature entity, int xz, int y) {
        return generateRandomPos(entity, xz, y, null, true);
    }

    public static Vec3d findRandomTargetBlockTowards(EntityCreature entity, int xz, int y, Vec3d target) {
        return entity == null || target == null ? null : generateRandomPos(entity, xz, y,
                new Vec3d(target.x - entity.mcc$x(), target.y - entity.mcc$y(), target.z - entity.mcc$z()), true);
    }

    public static Vec3d findRandomTargetBlockAwayFrom(EntityCreature entity, int xz, int y, Vec3d target) {
        return entity == null || target == null ? null : generateRandomPos(entity, xz, y,
                new Vec3d(entity.mcc$x() - target.x, entity.mcc$y() - target.y, entity.mcc$z() - target.z), true);
    }

    private static Vec3d generateRandomPos(EntityCreature entity, int xz, int y, Vec3d direction, boolean water) {
        if (entity == null || entity.getNavigator() == null) return null;
        var random = entity.getRNG();
        boolean hasHome = entity.hasHome();
        BlockPos home = entity.getHomePosition();
        double range = entity.getMaximumHomeDistance() + xz;
        boolean restrict = hasHome && home.distanceSq(new BlockPos(entity.mcc$x(), entity.mcc$y(), entity.mcc$z())) + 4.0D < range * range;
        Vec3d best = null;
        float bestWeight = -99999.0F;
        // Modern DefaultRandomPos also rejects path maluses before scoring; 1.12 delegates that choice to the mod.
        for (int attempt = 0; attempt < 10; attempt++) {
            int dx = random.nextInt(2 * xz + 1) - xz;
            int dy = random.nextInt(2 * y + 1) - y;
            int dz = random.nextInt(2 * xz + 1) - xz;
            if (direction != null && dx * direction.x + dz * direction.z < 0.0D) continue;
            if (hasHome && xz > 1) {
                dx += entity.mcc$x() > home.getX() ? -random.nextInt(xz / 2) : random.nextInt(xz / 2);
                dz += entity.mcc$z() > home.getZ() ? -random.nextInt(xz / 2) : random.nextInt(xz / 2);
            }
            BlockPos pos = new BlockPos(entity.mcc$x() + dx, entity.mcc$y() + dy, entity.mcc$z() + dz);
            if (restrict && !entity.isWithinHomeDistanceFromPosition(pos)) continue;
            if (!entity.getNavigator().canEntityStandOnPos(pos)) continue;
            if (!water) {
                pos = moveAboveSolid(pos, entity);
                if (isWaterDestination(pos, entity)) continue;
            }
            float weight = entity.getBlockPathWeight(pos);
            if (weight > bestWeight) {
                bestWeight = weight;
                best = new Vec3d(entity.mcc$x() + dx, entity.mcc$y() + dy, entity.mcc$z() + dz);
            }
        }
        return best;
    }

    /** A random spot whose place above the ground is not in water. The spot itself keeps its height, as in 1.12.2: the navigator finds the ground. */
    public static Vec3d getLandPos(EntityCreature entity, int xz, int y) {
        return generateRandomPos(entity, xz, y, null, false);
    }

    private static BlockPos moveAboveSolid(BlockPos pos, EntityCreature entity) {
        World world = Entity.mcc$get$world(entity);
        if (!world.getBlockState(pos).getMaterial().isSolid()) return pos;
        BlockPos up = pos.up();
        while (up.getY() < world.getHeight() && world.getBlockState(up).getMaterial().isSolid()) up = up.up();
        return up;
    }

    private static boolean isWaterDestination(BlockPos pos, EntityCreature entity) {
        return Entity.mcc$get$world(entity).getBlockState(pos).getMaterial() == Material.WATER;
    }
}
