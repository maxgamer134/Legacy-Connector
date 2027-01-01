package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.world.level.pathfinder.AmphibiousNodeEvaluator;

/**
 * 1.16's {@code TurtleNodeEvaluator} (MCP WalkAndSwimNodeProcessor; forward stage A1, mc-classes.tsv): the walk-and-swim path nodes turtles used.
 * 1.19 renamed it {@link AmphibiousNodeEvaluator} and gave it a flag for frogs, which prefer shallow water; turtles (and 1.16's evaluator) do not,
 * so {@code new TurtleNodeEvaluator()} and a mod subclass's {@code super()} make the evaluator without that preference, as vanilla's turtles do.
 */
public class TurtleNodeEvaluator1165 extends AmphibiousNodeEvaluator {
    public TurtleNodeEvaluator1165() {
        super(false);
    }

    /** 1.16's name of {@code getTarget}. */
    public net.minecraft.world.level.pathfinder.Target getGoal(double x, double y, double z) {
        return getTarget(x, y, z);
    }
}
