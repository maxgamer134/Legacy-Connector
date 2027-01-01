package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.BinaryHeap;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * The modern navigations of the mobs hosted as 1.12.2. {@code PathFinder.findPath} of 1.9.4, 1.10.2, 1.11.2 and 1.12.2 ends a search after 200 places,
 * whatever the mob; the modern game allows 16 for each block of the mob's follow range. Old tasks ask for a path to a place they may not reach at every
 * third tick, and such a search always goes to its end: a mob with a range of 28 looked at 448 places each time. A mob with a short range gave up earlier
 * than it used to. 1.8.9 has no such count (its search ends at the target or when no place is left), so a 1.8.9 mob keeps what the modern game allows
 * and its search.
 */
final class Navigation1122 {
    /** The count in {@code PathFinder.findPath(PathPoint, PathPoint, float)} of 1.9.4 to 1.12.2; both games count the same way. */
    static final int PLACES = 200;

    private Navigation1122() {
    }

    /** Asks for the mob's version at each search: the navigation is made in the constructor of the mob, before its legacy object is known. */
    static class Search extends PathFinder {
        private final int offered;
        private final NodeEvaluator nodeEvaluator;

        Search(NodeEvaluator evaluator, int offered) {
            super(evaluator, PLACES);
            this.offered = offered;
            this.nodeEvaluator = evaluator;
        }

        @Override
        public Path findPath(PathNavigationRegion region, Mob mob, Set<BlockPos> targets, float range, int accuracy, float multiplier) {
            // the game multiplies PLACES by this and cuts the fraction off
            boolean old = sourceVersion(mob).startsWith("1.8");
            if (old) multiplier *= (offered + 0.5F) / PLACES;
            if (old || targets.size() != 1) return super.findPath(region, mob, targets, range, accuracy, multiplier);
            nodeEvaluator.prepare(region, mob);
            try {
                Node start = nodeEvaluator.getStart();
                BlockPos to = targets.iterator().next();
                return start == null ? null : search(start, to, nodeEvaluator.getTarget(to.getX(), to.getY(), to.getZ()), range, accuracy, (int) (PLACES * multiplier));
            } finally {
                nodeEvaluator.done();
            }
        }

        private final BinaryHeap open = new BinaryHeap();
        private final Node[] options = new Node[32];

        /**
         * {@code PathFinder.findPath(PathPoint, PathPoint, float)} of 1.9.4 to 1.12.2 over the game's nodes. It measures along the axes, so a corner costs
         * what the two steps around it cost and a mob walks straight for longer; the way ends at the place nearest to the target, and there is none when
         * that is where the mob stands. The game measures as the crow flies and hurries towards the target.
         */
        private Path search(Node start, BlockPos to, Node target, float range, int accuracy, int places) {
            start.g = 0.0F;
            start.h = start.distanceManhattan(target);
            start.f = start.h;
            open.clear();
            open.insert(start);
            Node best = start;
            boolean reached = false;
            for (int visited = 1; !open.isEmpty() && visited < places; visited++) {
                Node node = open.pop();
                if (node.distanceManhattan(target) <= accuracy) {
                    best = node;
                    reached = true;
                    break;
                }
                if (node.distanceManhattan(target) < best.distanceManhattan(target)) best = node;
                node.closed = true;
                int n = nodeEvaluator.getNeighbors(options, node);
                for (int i = 0; i < n; i++) {
                    Node next = options[i];
                    if (next.distanceTo(target) >= range) continue; // asked by the node processors of the time
                    float step = node.distanceManhattan(next);
                    next.walkedDistance = node.walkedDistance + step;
                    float way = node.g + step + next.costMalus;
                    if (next.walkedDistance >= range || next.inOpenSet() && way >= next.g) continue;
                    next.cameFrom = node;
                    next.g = way;
                    next.h = next.distanceManhattan(target) + next.costMalus;
                    if (next.inOpenSet()) {
                        open.changeCost(next, next.g + next.h);
                    } else {
                        next.f = next.g + next.h;
                        open.insert(next);
                    }
                }
            }
            if (best == start) return null;
            var nodes = new ArrayList<Node>();
            for (Node node = best; node != null; node = node.cameFrom) nodes.add(node);
            Collections.reverse(nodes);
            return new Path(nodes, to, reached);
        }

        String sourceVersion(Mob mob) {
            return Navigation1122.sourceVersion(mob);
        }
    }

    static String sourceVersion(Mob mob) {
        return mob instanceof MobHost1122 host && host.mcc$legacy() != null ? LegacyCallers.sourceVersion(host.mcc$legacy().getClass()) : "";
    }

    /**
     * {@code WalkNodeProcessor.findPathOptions} of 1.9.4 to 1.12.2 offers a corner only where each of the two straight steps around it is no plain ground: a
     * mob crosses a free floor in straight lines. Where the game of today refuses a corner (a step that is blocked), it stays refused.
     */
    static class Walk extends WalkNodeEvaluator {
        @Override
        protected boolean isDiagonalValid(Node root, Node xNode, Node zNode) {
            return super.isDiagonalValid(root, xNode, zNode) && (!straight() || uneven(xNode) && uneven(zNode));
        }

        static boolean uneven(Node node) {
            return node.type == PathType.OPEN || node.costMalus != 0.0F;
        }

        /** Not for a 1.8.9 mob, which keeps the search of today. */
        boolean straight() {
            return !Navigation1122.sourceVersion(mob).startsWith("1.8");
        }
    }

    static class Ground extends GroundPathNavigation {
        Ground(Mob mob, Level level) {
            super(mob, level);
        }

        @Override
        protected PathFinder createPathFinder(int places) {
            nodeEvaluator = new Walk();
            nodeEvaluator.setCanPassDoors(true); // as the game's own
            return new Search(nodeEvaluator, places);
        }
    }

    static class Flying extends FlyingPathNavigation {
        Flying(Mob mob, Level level) {
            super(mob, level);
        }

        @Override
        protected PathFinder createPathFinder(int places) {
            super.createPathFinder(places);
            return new Search(nodeEvaluator, places);
        }
    }

    static class Water extends WaterBoundPathNavigation {
        Water(Mob mob, Level level) {
            super(mob, level);
        }

        @Override
        protected PathFinder createPathFinder(int places) {
            super.createPathFinder(places);
            return new Search(nodeEvaluator, places);
        }
    }
}
