package org.kylebeep.legacyconnector.v1_7_10.entity;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/** The ground navigation of the mobs hosted as 1.7.10 and older, and of the paths their mods ask a world for. */
public class Navigation1710 extends GroundPathNavigation {
    public Navigation1710(Mob mob, Level level) {
        super(mob, level);
    }

    @Override
    protected PathFinder createPathFinder(int places) {
        nodeEvaluator = new Walk();
        nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(nodeEvaluator, places);
    }

    /**
     * Whether ground is no further below {@code from} than {@code fall}: 1.7.10's search asked for no footing, but went down that far at most from cell to cell.
     * Where the game's search starts for a mob in the air ({@code WalkNodeEvaluator.getStart}), the first block below it that is in the way.
     */
    public static boolean groundBelow(net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos from, int fall) {
        var at = from.mutable();
        for (int down = 0; down <= fall && at.getY() > level.getMinBuildHeight(); down++) {
            at.move(net.minecraft.core.Direction.DOWN);
            var state = level.getBlockState(at);
            if (!state.isAir() && !state.isPathfindable(net.minecraft.world.level.pathfinder.PathComputationType.LAND)) return true;
        }
        return false;
    }

    /**
     * What a mob wider than a block stands on. 1.7.10's {@code PathFinder} looked at the cells under the mob one after the other, from its low corner, and
     * the first that is not free decided: ground there carries the mob, water or lava there shuts the place. The modern search takes ground under any of the
     * cells, so a wide mob that avoids water walked with its low corner over it.
     */
    static class Walk extends WalkNodeEvaluator {
        @Override
        public PathType getPathTypeOfMob(PathfindingContext context, int x, int y, int z, Mob mob) {
            PathType type = super.getPathTypeOfMob(context, x, y, z, mob);
            if (type == PathType.OPEN || entityWidth == 1 && entityDepth == 1 || mob.getPathfindingMalus(type) < 0.0F) return type;
            for (int i = 0; i < entityWidth; i++) {
                for (int k = 0; k < entityDepth; k++) {
                    PathType below = context.getPathTypeFromState(x + i, y - 1, z + k);
                    if (below == PathType.OPEN) continue;
                    boolean shut = below == PathType.WATER || below == PathType.LAVA && !mob.isInLava();
                    return shut && mob.getPathfindingMalus(below) < 0.0F ? below : type;
                }
            }
            return type;
        }
    }
}
