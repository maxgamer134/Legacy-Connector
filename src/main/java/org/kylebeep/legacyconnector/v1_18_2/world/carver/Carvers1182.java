package org.kylebeep.legacyconnector.v1_18_2.world.carver;

import java.util.Map;
import java.util.Set;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.valueproviders.FloatProvider;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.carver.CanyonCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarverDebugSettings;
import net.minecraft.world.level.levelgen.carver.CaveCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;

/**
 * Carver configurations of 1.18.2 jars (forward stage B): 1.19 added the blocks a carver may replace. 1.18.2 carvers replaced the overworld's
 * carvable blocks, so the configuration gets {@code #minecraft:overworld_carver_replaceables}. A 1.18.2 carver that set its own
 * {@code replaceableBlocks} (a dimension of its own stone) replaces those instead: the set is kept per carver here, and
 * {@code WorldCarverReplaceableMixin} answers 1.21.1's {@code canReplaceBlock(config, state)} from it for such a carver only.
 */
public final class Carvers1182 {
    private Carvers1182() {}

    /** Also the argument added to the super call of a mod's own configuration class. */
    public static HolderSet<Block> replaceable() {
        return BuiltinRegistries1192.tag(Registries.BLOCK, BlockTags.OVERWORLD_CARVER_REPLACEABLES);
    }

    /** The debug settings of 1.18.2's constructors that took a boolean (the debug block was a crimson button). */
    public static CarverDebugSettings debug(boolean debug) {
        return debug ? CarverDebugSettings.of(true, Blocks.CRIMSON_BUTTON.defaultBlockState()) : CarverDebugSettings.DEFAULT;
    }

    public static CarverConfiguration newCarver(float probability, HeightProvider y, FloatProvider yScale, VerticalAnchor lavaLevel,
            CarverDebugSettings debug) {
        return new CarverConfiguration(probability, y, yScale, lavaLevel, debug, replaceable());
    }

    public static CaveCarverConfiguration newCave(float probability, HeightProvider y, FloatProvider yScale, VerticalAnchor lavaLevel,
            CarverDebugSettings debug, FloatProvider horizontal, FloatProvider vertical, FloatProvider floor) {
        return new CaveCarverConfiguration(probability, y, yScale, lavaLevel, debug, replaceable(), horizontal, vertical, floor);
    }

    public static CaveCarverConfiguration newCave(float probability, HeightProvider y, FloatProvider yScale, VerticalAnchor lavaLevel, boolean debug,
            FloatProvider horizontal, FloatProvider vertical, FloatProvider floor) {
        return newCave(probability, y, yScale, lavaLevel, debug(debug), horizontal, vertical, floor);
    }

    /** 1.17.1's constructors took an aquifer flag before the debug settings; 1.18 made aquifers the dimension's. */
    public static CarverConfiguration newCarver(float probability, HeightProvider y, FloatProvider yScale, VerticalAnchor lavaLevel, boolean aquifers,
            CarverDebugSettings debug) {
        return newCarver(probability, y, yScale, lavaLevel, debug);
    }

    public static CaveCarverConfiguration newCave(float probability, HeightProvider y, FloatProvider yScale, VerticalAnchor lavaLevel, boolean aquifers,
            CarverDebugSettings debug, FloatProvider horizontal, FloatProvider vertical, FloatProvider floor) {
        return newCave(probability, y, yScale, lavaLevel, debug, horizontal, vertical, floor);
    }

    public static CanyonCarverConfiguration newCanyon(float probability, HeightProvider y, FloatProvider yScale, VerticalAnchor lavaLevel, boolean aquifers,
            CarverDebugSettings debug, FloatProvider verticalRotation, CanyonCarverConfiguration.CanyonShapeConfiguration shape) {
        return newCanyon(probability, y, yScale, lavaLevel, debug, verticalRotation, shape);
    }

    public static CanyonCarverConfiguration newCanyon(float probability, HeightProvider y, FloatProvider yScale, VerticalAnchor lavaLevel,
            CarverDebugSettings debug, FloatProvider verticalRotation, CanyonCarverConfiguration.CanyonShapeConfiguration shape) {
        return new CanyonCarverConfiguration(probability, y, yScale, lavaLevel, debug, replaceable(), verticalRotation, shape);
    }

    /** The blocks a 1.18.2 carver set as replaceable, by carver (only carvers whose code wrote the field are here). */
    private static final Map<WorldCarver<?>, Set<Block>> REPLACEABLE = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code carver.replaceableBlocks = blocks} (1.18.2 field). */
    public static void setReplaceableBlocks(WorldCarver<?> carver, Set<Block> blocks) {
        if (blocks == null) REPLACEABLE.remove(carver);
        else REPLACEABLE.put(carver, blocks);
    }

    /**
     * {@code carver.replaceableBlocks} (1.18.2 field): the set the carver's code wrote, else none (1.18.2's default list became the configuration's
     * tag, which is not bound while carvers are made).
     */
    public static Set<Block> replaceableBlocks(WorldCarver<?> carver) {
        Set<Block> blocks = REPLACEABLE.get(carver);
        return blocks != null ? blocks : Set.of();
    }

    /** The set a 1.18.2 carver wrote, or null for a carver that kept the default (the configuration decides). */
    public static Set<Block> replaceableOf(WorldCarver<?> carver) {
        return REPLACEABLE.isEmpty() ? null : REPLACEABLE.get(carver);
    }

    /** {@code carver.canReplaceBlock(state)} (1.18.2): the carver's own set, else the overworld's carvable blocks; a game carver's set adds to those. */
    public static boolean canReplaceBlock(WorldCarver<?> carver, BlockState state) {
        // a 1.16 mod's carver keeps its blocks itself
        if (carver instanceof org.kylebeep.legacyconnector.v1_16_5.world.WorldCarver1165 own) return own.replaces(state);
        Set<Block> blocks = replaceableOf(carver);
        if (blocks == null || isGameCarver(carver) && state.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES)) {
            return state.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES);
        }
        return blocks.contains(state.getBlock());
    }

    /**
     * Whether the carver is one of the game's own (cave, canyon, nether cave). Its 1.18.2 set was the default list, which a mod read and widened with its
     * own stone (All the Modium's ancient stone); the read answers no list here, so a set written for it only adds to what the configuration carves.
     */
    public static boolean isGameCarver(WorldCarver<?> carver) {
        net.minecraft.resources.ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.CARVER.getKey(carver);
        return id != null && "minecraft".equals(id.getNamespace());
    }
}
