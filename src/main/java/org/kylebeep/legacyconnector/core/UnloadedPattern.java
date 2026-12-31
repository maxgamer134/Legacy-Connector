package org.kylebeep.legacyconnector.core;

import java.util.function.Predicate;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;

/**
 * A pumpkin or a wither skull looks for the shape of a golem around it when it is placed. A block of that shape in a chunk that is not loaded has no state.
 * Up to 1.12 such a block was not air, so there was no golem; today's test for air asks the missing state itself and throws. A player never places a block so
 * near the edge of the loaded area, an old mod that builds a house on its own does, and lost the rest of the house.
 */
public final class UnloadedPattern {
    private UnloadedPattern() {}

    /** The pattern's own answer; no match where it cannot answer for a block that is not loaded. */
    public static boolean matches(Predicate<BlockInWorld> part, BlockInWorld block) {
        if (block == null || block.getState() != null) return part.test(block);
        try {
            return part.test(block); // a part that takes any block takes this one too
        } catch (NullPointerException e) {
            return false;
        }
    }
}
