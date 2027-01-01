package org.kylebeep.legacyconnector.core;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FungusBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.NetherSproutsBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.RootsBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.SeagrassBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.AttachedStemBlock;

/**
 * What a block the old games never had (crimson roots, cherry leaves, a flower of a modern mod) is in their terms. Old mods tell plants by class
 * ({@code BlockBush}, {@code IShearable}): mowers, harvesters and generators passed by every plant that came later.
 */
public final class LaterBlocks {
    private LaterBlocks() {}

    public enum Kind {
        /** A plant that is no crop: {@code BlockBush}. */
        PLANT,
        /** One that shears take as well. */
        SHEARED_PLANT,
        LEAVES,
        OTHER
    }

    /** Crops stay out: old mods read a crop's age from metadata, which a later crop does not have, and a mower spares crops. */
    public static Kind kind(Block block) {
        if (block instanceof LeavesBlock) return Kind.LEAVES;
        if (!(block instanceof BushBlock) || block instanceof CropBlock || block instanceof PitcherCropBlock || block instanceof StemBlock
                || block instanceof AttachedStemBlock || block instanceof NetherWartBlock) return Kind.OTHER;
        return block instanceof SeagrassBlock ? Kind.SHEARED_PLANT : Kind.PLANT;
    }

    /** The name of the old {@code EnumPlantType} (capitalised as there) that a later plant has. */
    public static String plantType(Block block) {
        if (block instanceof SeaPickleBlock || block instanceof LiquidBlockContainer) return "Water";
        return block instanceof RootsBlock || block instanceof NetherSproutsBlock || block instanceof FungusBlock ? "Nether" : "Plains";
    }
}
