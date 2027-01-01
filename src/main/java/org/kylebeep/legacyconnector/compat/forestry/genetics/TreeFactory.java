package org.kylebeep.legacyconnector.compat.forestry.genetics;

import forestry.api.IForestryApi;
import forestry.api.arboriculture.WoodBlockKind;
import forestry.arboriculture.wood.ForestryWoodType;
import java.awt.Color;
import java.util.Map;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumLeafType;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumWoodType;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpecies;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpeciesCustom;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IGermlingIconProvider;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ILeafIconProvider;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeFactory;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeGenerator;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeMutationCustom;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeMutationFactory;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IWoodItemAccess;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;
import legacyconnector.v1_7_10.forestry.api.genetics.IClassification;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;

/** What {@code TreeManager} gives mods to make trees with, and Forestry's woods. */
public final class TreeFactory implements ITreeFactory, ITreeMutationFactory, IWoodItemAccess {
    /** Forestry 4's woods that Forestry CE calls something else. */
    private static final Map<EnumWoodType, String> WOODS = Map.of(EnumWoodType.ACACIA, "CAMELTHORN", EnumWoodType.CHERRY, "SOUR_CHERRY", EnumWoodType.CITRUS, "LEMON",
            EnumWoodType.GIGANTEUM, "GIANT_SEQUOIA", EnumWoodType.ZEBRAWOOD, "ZEBRANO");

    @Override
    public IAlleleTreeSpeciesCustom createSpecies(String uid, String name, String authority, String description, boolean dominant, IClassification branch, String binomial,
            ILeafIconProvider leaves, IGermlingIconProvider germlings, ITreeGenerator generator) {
        TreeSpecies made = new TreeSpecies(uid, name, authority, description, dominant, branch, binomial, leaves, germlings, generator);
        LegacyAlleles.registry().registerAllele(made, new IChromosomeType[] {EnumTreeChromosome.SPECIES});
        return made;
    }

    @Override
    public ILeafIconProvider getLeafIconProvider(EnumLeafType type, Color colour, Color pollinated) {
        return new ILeafIconProvider() {
            @Override public IIcon getIcon(boolean isPollinated, boolean fancy) { return TreeClient.leaf(type, isPollinated, fancy); }
            @Override public int getColor(boolean isPollinated) { return (isPollinated ? pollinated : colour).getRGB(); }
        };
    }

    @Override
    public ITreeMutationCustom createMutation(IAlleleTreeSpecies first, IAlleleTreeSpecies second, IAllele[] result, int chance) {
        TreeMutation made = new TreeMutation(first, second, result, chance);
        TreeRoot.INSTANCE.registerMutation(made);
        return made;
    }

    private static ItemStack wood(EnumWoodType wood, WoodBlockKind kind, boolean fireproof) {
        return ItemStack.mcc$wrap(IForestryApi.INSTANCE.getTreeManager().getStack(ForestryWoodType.valueOf(WOODS.getOrDefault(wood, wood.name())), kind, fireproof));
    }

    @Override public ItemStack getLog(EnumWoodType wood, boolean fireproof) { return wood(wood, WoodBlockKind.LOG, fireproof); }
    @Override public ItemStack getPlanks(EnumWoodType wood, boolean fireproof) { return wood(wood, WoodBlockKind.PLANKS, fireproof); }
    @Override public ItemStack getSlab(EnumWoodType wood, boolean fireproof) { return wood(wood, WoodBlockKind.SLAB, fireproof); }
    @Override public ItemStack getFence(EnumWoodType wood, boolean fireproof) { return wood(wood, WoodBlockKind.FENCE, fireproof); }
    @Override public ItemStack getStairs(EnumWoodType wood, boolean fireproof) { return wood(wood, WoodBlockKind.STAIRS, fireproof); }
}
