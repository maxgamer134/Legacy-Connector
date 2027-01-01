package org.kylebeep.legacyconnector.v1_20_1.migrate;

import legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable;
import legacyconnector.v1_20_1.net.minecraftforge.common.PlantType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What the game's plants answered as Forge's {@code IPlantable} (read from Forge 1.16.5 to 1.20.1: {@code BushBlock}, {@code StemBlock}, {@code CactusBlock},
 * {@code SugarCaneBlock} and the defaults of the interface). The game's classes have the interface through mixins, which the loader does not see: a mod's
 * plant that calls {@code super.getPlantType(level, pos)} names the game's class, so those calls come here ({@code mc-calls.tsv}).
 */
public final class PlantTypes1201 {
    private PlantTypes1201() {}

    /** The interface's own answer, by the game's class or block; a stem's was an override with the same answer as a crop's. */
    public static PlantType byDefault(Object plant) {
        if (plant instanceof CropBlock || plant instanceof StemBlock || plant == Blocks.PITCHER_CROP) return PlantType.CROP;
        if (plant == Blocks.DEAD_BUSH) return PlantType.DESERT;
        if (plant == Blocks.LILY_PAD) return PlantType.WATER;
        if (plant == Blocks.RED_MUSHROOM || plant == Blocks.BROWN_MUSHROOM) return PlantType.CAVE;
        if (plant == Blocks.NETHER_WART) return PlantType.NETHER;
        return PlantType.PLAINS;
    }

    /** {@code super.getPlantType(level, pos)} into a class of the game. */
    public static PlantType superType(Block plant, BlockGetter level, BlockPos pos) {
        return plant instanceof CactusBlock ? PlantType.DESERT : plant instanceof SugarCaneBlock ? PlantType.BEACH : byDefault(plant);
    }

    /** {@code plant.getPlantType(level, pos)}: the plant's own answer. */
    public static PlantType type(Block plant, BlockGetter level, BlockPos pos) {
        return plant instanceof IPlantable own ? own.getPlantType(level, pos) : superType(plant, level, pos);
    }

    /** {@code super.getPlant(level, pos)} into a class of the game: its state there, else the default one; a cactus and a sugar cane always the default one. */
    public static BlockState superPlant(Block plant, BlockGetter level, BlockPos pos) {
        if (plant instanceof CactusBlock || plant instanceof SugarCaneBlock) return plant.defaultBlockState();
        BlockState state = level.getBlockState(pos);
        return state.is(plant) ? state : plant.defaultBlockState();
    }

    /** {@code plant.getPlant(level, pos)}: the plant's own answer. */
    public static BlockState plant(Block plant, BlockGetter level, BlockPos pos) {
        return plant instanceof IPlantable own ? own.getPlant(level, pos) : superPlant(plant, level, pos);
    }
}
