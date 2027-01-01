package testmod1122;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWander;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.NodeProcessor;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.Path;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.PathFinder;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigate;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateGround;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.WalkNodeProcessor;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** A mob that strolls with a navigator of its mod; made without a constructor. */
public class Strollers1122 {
    public static class Mob extends EntityCreature {
        public PathNavigate own;
        public Random dice;

        public Mob(World world) { super(world); }
        @Override public PathNavigate getNavigator() { return own; }
        @Override public Random getRNG() { return dice; }
        @Override public boolean hasHome() { return false; }
        @Override public float getBlockPathWeight(BlockPos pos) { return 0.0F; }
        @Override public int getIdleTime() { return 0; }
    }

    /** Always goes, to the same place. */
    public static class There extends EntityAIWander {
        public There(EntityCreature mob, double speed) { super(mob, speed, 1); }
        @Override public Vec3d getPosition() { return new Vec3d(5.0D, 64.0D, 7.0D); }
    }

    /** Notes where it is sent, and lets every place do. */
    public static class Noting extends PathNavigateGround {
        public final List<String> sent = new ArrayList<>();
        public Path way;
        public boolean none = true;

        public Noting(EntityLiving mob, World world) { super(mob, world); }
        @Override public boolean tryMoveToXYZ(double x, double y, double z, double speed) { sent.add("place " + x + " " + y + " " + z + " at " + speed); return true; }
        @Override public boolean tryMoveToEntityLiving(Entity target, double speed) { sent.add("entity at " + speed); return true; }
        @Override public boolean setPath(Path path, double speed) { sent.add("path of " + path.getCurrentPathLength() + " at " + speed); return true; }
        @Override public Path getPathToPos(BlockPos pos) { sent.add("asked for " + pos.getX() + " " + pos.getY() + " " + pos.getZ()); return way; }
        @Override public boolean canEntityStandOnPos(BlockPos pos) { return true; }
        @Override public boolean noPath() { return none; }
    }

    /** Searches with a finder of its own, which notes the place it is given. */
    public static class Searching extends PathNavigateGround {
        public static final List<String> SEARCHED = new ArrayList<>();

        public Searching(EntityLiving mob, World world) { super(mob, world); }
        @Override public boolean canNavigate() { return true; }
        @Override public float getPathSearchRange() { return 16.0F; }
        @Override public Path getPath() { return null; }

        @Override
        public PathFinder getPathFinder() {
            nodeProcessor = new WalkNodeProcessor();
            return new PathFinder(nodeProcessor) {
                @Override
                public Path findPath(IBlockAccess world, EntityLiving mob, BlockPos pos, float range) {
                    SEARCHED.add(pos.getX() + " " + pos.getY() + " " + pos.getZ());
                    return null;
                }
            };
        }
    }
}
