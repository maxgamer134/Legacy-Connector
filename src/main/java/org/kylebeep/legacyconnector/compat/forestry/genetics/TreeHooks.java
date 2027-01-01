package org.kylebeep.legacyconnector.compat.forestry.genetics;

import forestry.api.arboriculture.genetics.ITree;
import forestry.api.arboriculture.genetics.TreeLifeStage;
import forestry.api.core.genetics.ILifeStage;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumGermlingType;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;

/** What Forestry CE's trees are asked and only the old genes know ({@code mixin.compat}). */
public final class TreeHooks {
    private TreeHooks() {}

    /** Whether the soil is one that the plant types of the tree allow: a cactus-like tree on sand, a water one in a lake. */
    public static boolean stands(ITree tree, BlockGetter level, BlockPos pos) {
        if (TreeRoot.INSTANCE == null || !(level instanceof LevelAccessor known)) return false;
        World world = World.mcc$wrap(known);
        return world != null && TreeIndividual.stands(world, pos.getX(), pos.getY(), pos.getZ(), ModernTrees.toLegacy(tree).getPlantTypes());
    }

    /** The colours a legacy mod gives its saplings and pollen. */
    public static int colour(ResourceLocation species, ILifeStage stage, int pass, int colour) {
        var own = TreeRoot.INSTANCE == null ? null : ModernTrees.own(species);
        return own == null ? colour : own.getGermlingColour(stage == TreeLifeStage.POLLEN ? EnumGermlingType.POLLEN : EnumGermlingType.SAPLING, pass) & 0xffffff;
    }
}
