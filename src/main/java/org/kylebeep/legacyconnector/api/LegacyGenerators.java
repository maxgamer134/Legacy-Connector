package org.kylebeep.legacyconnector.api;

import java.util.Random;
import javax.annotation.Nullable;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.api.internal.GeneratorAnswers;

/**
 * The generators of the old game that mods use as they are or extend (API 0.5): ore veins, patches of plants, lakes, springs, big oaks and desert wells. An
 * addon can answer for them, for instance with today's features. The mods' code stays as it is: it makes the same generators with the same arguments, and
 * its own subclasses run their own code. Only where that code reaches the old game's {@code generate} is the addon asked. Without an addon, and
 * where it answers {@link Result#NOT_MINE}, the layer's own copy of the old generator runs.
 */
public final class LegacyGenerators {
    private LegacyGenerators() {}

    /** Which of the old game's generators is asked, by its class. More may come: an answer says {@link Result#NOT_MINE} to those it does not know. */
    public enum Kind {
        /** {@code WorldGenMinable} */
        ORE,
        /** {@code WorldGenFlowers}; also {@code WorldGenBush}, which 1.12.2 has for the mushrooms 1.7.10 made with the flowers' class */
        FLOWERS,
        /** {@code WorldGenTallGrass} */
        TALL_GRASS,
        /** {@code WorldGenDeadBush} */
        DEAD_BUSHES,
        /** {@code WorldGenLakes} */
        LAKE,
        /** {@code WorldGenLiquids} */
        SPRING,
        /** {@code WorldGenDoublePlant} */
        DOUBLE_PLANTS,
        /** {@code WorldGenPumpkin} */
        PUMPKINS,
        /**
         * {@code WorldGenBigTree}, also when a sapling grows into one. Asked only where the ground holds a tree by the old rule, and not for one that a mod
         * gave other proportions.
         */
        BIG_OAK,
        /** {@code WorldGenDesertWells}; its block is the sandstone. The old one draws nothing from the random. */
        DESERT_WELL
    }

    /** What became of a call. */
    public enum Result {
        /** The addon made it: {@code generate} returns true. */
        YES,
        /** The addon looked and nothing fits there: {@code generate} returns false. */
        NO,
        /** The old generator runs. Only an answer that has placed nothing and drawn nothing from the random may say so. */
        NOT_MINE
    }

    /** Makes in the place of an old generator what a mod asked it for. */
    @FunctionalInterface
    public interface Answer {
        /**
         * One call of {@code generate}. Several threads ask at once, each for its own chunk: keep nothing between two calls, not even a buffer, and draw
         * numbers from {@code random} only, as many in the same land each time. A generator goes on with the same random afterwards, and a world is only the same
         * twice if the numbers are. Where the deeper world gives old generators a deep layer, one call of the mod comes several times, once for each depth;
         * every time the same numbers have to be drawn ({@link Land#oresOnly}).
         *
         * <p>When this throws before it placed anything, the old generator runs for the call; once something is placed the call ends there.
         *
         * @param generator the mod's generator, an object of the old class or of a subclass
         * @param x         the place the mod named, in its own heights; the old generators add their offset (8 to x and z of a vein, minus 8 for a lake) themselves
         */
        Result place(Object generator, Land land, Random random, int x, int y, int z);
    }

    /**
     * The mod's world and what the generator is to put there, for one call. All places are in the mod's own coordinates: what the layer does with the
     * writes of an old generator (it moves whole ore veins into the deeper world, keeps blocks for chunks that are not there yet, leaves buildings
     * alone) it does here too. It lives for this one call: when {@link Answer#place} has returned, whatever would read or write the world
     * throws.
     */
    public interface Land {
        Kind kind();

        /** The block the generator was made with. */
        BlockState block();

        /** How many blocks an ore vein was asked to have; 0 for the other kinds. */
        int size();

        /**
         * The level behind the mod's world, a generation region most of the time; null for a world of a mod's own without one. For its height, its biomes and
         * the like: its blocks are not the ones the mod sees in a deep pass, and blocks written into it go past the layer.
         */
        @Nullable
        LevelAccessor level();

        /**
         * Whether a pass is running that keeps ores only, for a kind that is none. Nothing can be placed; the land is shown at its real height, so that the call
         * draws the same numbers as in the pass that keeps its blocks and the ores after it come out at the same places.
         */
        boolean oresOnly();

        /** The block there; null where nothing can be read. */
        @Nullable
        BlockState at(int x, int y, int z);

        /** The height the old generator of this kind starts from at this place: patches of grass and dead bushes and lakes look for the ground below, the others stay. */
        int ground(int x, int y, int z);

        /**
         * Whether the generator's block may go there by the old rules, which ask the mod's own blocks: for an ore whether it replaces the block there, for a plant
         * whether there is air and the plant can stay, for a big oak whether wood may take the place, for a well whether the block is sand it may stand on. Always true for lakes and springs.
         */
        boolean takes(int x, int y, int z);

        /** Puts the generator's own block there, with its metadata; a spring also starts to flow, and a double plant gets its upper half. False if the world did not take it. */
        boolean place(int x, int y, int z);

        /**
         * Puts a block of today's game there (the air over a lake, the stone around lava). A big oak's leaves go into air and
         * other leaves only. False if the world did not take it.
         */
        boolean put(int x, int y, int z, BlockState state);
    }

    /**
     * Has {@code answer} asked from now on. Once, while the game loads: a world must not change its generators.
     *
     * @throws IllegalStateException when another addon answers already, or a world is there
     */
    public static void answerWith(Answer answer) {
        GeneratorAnswers.answerWith(answer);
    }
}
