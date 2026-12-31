package org.kylebeep.legacyconnector.core;

import java.util.Arrays;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.pathfinder.PathTypeCache;

/** For the scene branch only, never joined: what a mob's search costs with the old blocks' own answer and with the modern rule in its place, in turn in one game. */
public final class PathCost {
    /** The modern rule answers, as before the repair. */
    public static boolean old;
    public static boolean count;
    public static long asks, typed, kinds;

    private PathCost() {}

    /** The blocks whose path answer the repair changes, over all their states. */
    public static String differs() {
        var shut = new TreeSet<String>();
        var open = new TreeSet<String>();
        int all = 0;
        for (var block : BuiltInRegistries.BLOCK) {
            if (!(block instanceof FluidProof)) continue;
            all++;
            for (var state : block.getStateDefinition().getPossibleStates()) {
                old = false;
                boolean now = state.isPathfindable(PathComputationType.LAND);
                old = true;
                boolean before = state.isPathfindable(PathComputationType.LAND);
                old = false;
                if (now != before) (now ? open : shut).add(BuiltInRegistries.BLOCK.getKey(block).toString());
            }
        }
        return "DIFFERS of " + all + " shut=" + shut.size() + " " + shut + " open=" + open.size() + " " + open;
    }

    public static String run(ServerLevel level, Mob mob, BlockPos target, String name, int each) throws ReflectiveOperationException {
        var types = PathTypeCache.class.getDeclaredField("pathTypes");
        types.setAccessible(true);
        var kept = (Object[]) types.get(level.getPathTypeCache());
        var times = new long[each];
        var out = new StringBuilder("COSTAB ").append(name);
        try {
            for (int round = -2; round < 4; round++) { // the first two are thrown away
                old = (round & 1) != 0;
                for (int i = 0; i < each; i++) {
                    Arrays.fill(kept, null);
                    long start = System.nanoTime();
                    mob.getNavigation().createPath(target, 1);
                    times[i] = System.nanoTime() - start;
                }
                if (round < 0) continue;
                Arrays.sort(times);
                out.append(old ? " old=" : " new=").append(times[each / 2] / 1000).append("us(low ").append(times[each / 10] / 1000).append(')');
            }
            String first = null;
            for (int side = 0; side < 2; side++) {
                old = side == 1;
                Arrays.fill(kept, null);
                asks = typed = kinds = 0;
                count = true;
                Path path = mob.getNavigation().createPath(target, 1);
                count = false;
                int cells = 0;
                for (Object type : kept) if (type != null) cells++;
                var way = new StringBuilder();
                for (int i = 0; path != null && i < path.getNodeCount(); i++) way.append(path.getNodePos(i).toShortString()).append(';');
                out.append(old ? " | old:" : " | new:").append(" nodes=").append(path == null ? 0 : path.getNodeCount()).append(" cells=").append(cells)
                        .append(" oldblocks=").append(typed).append(" asks=").append(asks).append(" kinds=").append(kinds);
                if (side == 0) first = way.toString();
                else out.append(" | samepath=").append(way.toString().equals(first));
            }
        } finally {
            old = count = false;
        }
        return out.toString();
    }
}
