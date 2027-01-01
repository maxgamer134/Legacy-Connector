package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.Target;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * Node evaluator members 1.20.1 had and 1.21.1 reshaped (rows in {@code mc-calls.tsv}, {@code mc-bridges.tsv}, {@code mc-overrides.tsv}): mods that subclass
 * {@code WalkNodeEvaluator} for big or special mobs call them on {@code this}. The protected members used here are reached through method handles (the evaluator subclasses override them, so the access transformer cannot open them).
 */
public final class PathfinderCompat1201 {
    private PathfinderCompat1201() {}

    /** Built on first use: a Minecraft class loaded by this helper's own initialiser could not be mixed into any more (HelperStaticInitTest). */
    private static final class Handles {
        static final java.lang.invoke.MethodHandle CACHED;
        static final java.lang.invoke.MethodHandle MOB;
        static final java.lang.invoke.MethodHandle DIAGONAL_ONE;
        static final java.lang.invoke.MethodHandle DIAGONAL_THREE;

        static {
            try {
                var lookup = java.lang.invoke.MethodHandles.privateLookupIn(WalkNodeEvaluator.class, java.lang.invoke.MethodHandles.lookup());
                CACHED = lookup.findVirtual(WalkNodeEvaluator.class, "getCachedPathType", java.lang.invoke.MethodType.methodType(PathType.class, int.class, int.class, int.class));
                MOB = lookup.findGetter(WalkNodeEvaluator.class, "mob", Mob.class);
                DIAGONAL_ONE = lookup.findVirtual(WalkNodeEvaluator.class, "isDiagonalValid", java.lang.invoke.MethodType.methodType(boolean.class, Node.class));
                DIAGONAL_THREE = lookup.findVirtual(WalkNodeEvaluator.class, "isDiagonalValid",
                        java.lang.invoke.MethodType.methodType(boolean.class, Node.class, Node.class, Node.class));
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    /** {@code getCachedBlockType(mob, x, y, z)}: the per-pathfind cached path type of a block; 1.21.1 keeps the mob in the evaluator. */
    public static PathType cachedBlockType(WalkNodeEvaluator evaluator, Mob mob, int x, int y, int z) {
        try {
            return (PathType) Handles.CACHED.invokeExact(evaluator, x, y, z);
        } catch (Throwable t) {
            throw sneaky(t);
        }
    }

    /**
     * 1.20.1's {@code isDiagonalValid(root, xNode, zNode, diagonal)}: 1.21.1 split it into the three-node check (heights, doors, fences) and the single-node
     * check of the diagonal neighbour.
     */
    public static boolean isDiagonalValid(WalkNodeEvaluator evaluator, Node root, Node xNode, Node zNode, Node diagonal) {
        String key = "isDiagonalValid(Lnet/minecraft/world/level/pathfinder/Node;Lnet/minecraft/world/level/pathfinder/Node;Lnet/minecraft/world/level/pathfinder/Node;Lnet/minecraft/world/level/pathfinder/Node;)Z";
        var own = AskedOverrides1201.own(evaluator, AskedOverrides1201.Diagonal.class, key);
        if (own != null) return own.isDiagonalValid(root, xNode, zNode, diagonal);
        if (evaluator instanceof AskedOverrides1201.Diagonal) return vanillaDiagonal(evaluator, root, xNode, zNode, diagonal);
        try {
            return (boolean) Handles.DIAGONAL_ONE.invokeExact(evaluator, diagonal) && (boolean) Handles.DIAGONAL_THREE.invokeExact(evaluator, root, xNode, zNode);
        } catch (Throwable t) {
            throw sneaky(t);
        }
    }

    /** 1.20.1's method itself, for the super call of an override: 1.21.1's two would come back to the override. */
    private static boolean vanillaDiagonal(WalkNodeEvaluator evaluator, Node root, Node xNode, Node zNode, Node diagonal) {
        if (diagonal == null || zNode == null || xNode == null || diagonal.closed || zNode.y > root.y || xNode.y > root.y) return false;
        if (xNode.type == PathType.WALKABLE_DOOR || zNode.type == PathType.WALKABLE_DOOR || diagonal.type == PathType.WALKABLE_DOOR) return false;
        boolean betweenPosts = zNode.type == PathType.FENCE && xNode.type == PathType.FENCE && evaluatorMob(evaluator).getBbWidth() < 0.5D;
        return diagonal.costMalus >= 0.0F && (zNode.y < root.y || zNode.costMalus >= 0.0F || betweenPosts)
                && (xNode.y < root.y || xNode.costMalus >= 0.0F || betweenPosts);
    }

    private static Mob evaluatorMob(WalkNodeEvaluator evaluator) {
        try {
            return (Mob) Handles.MOB.invoke(evaluator);
        } catch (Throwable t) {
            throw sneaky(t);
        }
    }

    /** {@code getTargetFromNode(node)}: a pathfinding target for a node. */
    public static Target targetFromNode(net.minecraft.world.level.pathfinder.NodeEvaluator evaluator, Node node) {
        return new Target(node);
    }

    /**
     * 1.20.1's static {@code WalkNodeEvaluator.checkNeighbourBlocks(level, pos, type)}: the danger a block's neighbours give it (fire, cactus, water
     * edge), each neighbour's own type through Forge's adjacency hooks first. 1.21.1 takes a pathfinding context and the coordinates; this is the same
     * walk with the level's blocks, the type of each neighbour as 1.21.1 reads it. Like the old method it leaves {@code pos} on the last neighbour read.
     */
    public static PathType checkNeighbourBlocks(BlockGetter level, net.minecraft.core.BlockPos.MutableBlockPos pos, PathType type) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    pos.set(x + dx, y + dy, z + dz);
                    PathType neighbour = WalkNodeEvaluator.getPathTypeFromState(level, pos);
                    net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
                    PathType adjacent = state.getAdjacentBlockPathType(level, pos, null, neighbour);
                    if (adjacent != null) return adjacent;
                    adjacent = state.getFluidState().getAdjacentBlockPathType(level, pos, null, neighbour);
                    if (adjacent != null) return adjacent;
                    if (neighbour == PathType.DAMAGE_OTHER) return PathType.DANGER_OTHER;
                    if (neighbour == PathType.DAMAGE_FIRE || neighbour == PathType.LAVA) return PathType.DANGER_FIRE;
                    if (neighbour == PathType.WATER) return PathType.WATER_BORDER;
                    if (neighbour == PathType.DAMAGE_CAUTIOUS) return PathType.DAMAGE_CAUTIOUS;
                }
            }
        }
        return type;
    }

    /** The block getter of a pathfinding context, for the old {@code getBlockPathType(getter, x, y, z, ...)} argument. */
    public static BlockGetter level(PathfindingContext context) {
        return context.level();
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException sneaky(Throwable t) throws T {
        throw (T) t;
    }
}
