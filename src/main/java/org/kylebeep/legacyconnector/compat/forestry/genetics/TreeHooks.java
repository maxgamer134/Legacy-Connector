package org.kylebeep.legacyconnector.compat.forestry.genetics;

import forestry.api.arboriculture.genetics.ITree;
import forestry.api.arboriculture.genetics.TreeLifeStage;
import forestry.api.core.genetics.ILifeStage;
import forestry.api.core.genetics.alleles.Allele;
import forestry.api.core.genetics.alleles.AllelePair;
import forestry.api.core.genetics.alleles.IChromosome;
import forestry.api.core.genetics.alleles.IKaryotype;
import forestry.api.core.genetics.alleles.TreeChromosomes;
import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumGermlingType;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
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

    /**
     * A genome read before Forestry CE has its species (recipes and advancements are read first, and CE's own name saplings): it says nothing of the chromosomes of
     * this layer, and CE would ask the species for them. They get what the species' genome has for them.
     */
    public static Map<IChromosome<?>, AllelePair<?>> complete(Map<IChromosome<?>, AllelePair<?>> genome, IKaryotype karyotype) {
        if (TreeRoot.INSTANCE == null || !karyotype.contains(ModernTrees.GROWTH)) return genome;
        var type = ModernTrees.type();
        return type != null && type.getSpeciesCount() > 0 ? genome : filled(genome, karyotype);
    }

    static Map<IChromosome<?>, AllelePair<?>> filled(Map<IChromosome<?>, AllelePair<?>> genome, IKaryotype karyotype) {
        Map<IChromosome<?>, AllelePair<?>> out = new LinkedHashMap<>(genome);
        AllelePair<?> species = genome.get(TreeChromosomes.SPECIES);
        IAlleleTreeSpecies own = species == null ? null : ModernTrees.own((ResourceLocation) species.active().value());
        IAllele[] template = own == null ? null : TreeRoot.template(own);
        for (EnumTreeChromosome c : TreeAlleles.OWN) {
            IChromosome<?> mine = ModernTrees.modern(c);
            IAllele a = template == null ? null : template[c.ordinal()];
            Allele<?> gene = a == null ? karyotype.getDefaultAllele(mine) : Allele.of(a.getUID(), a.isDominant());
            out.putIfAbsent(mine, AllelePair.both(gene));
        }
        return out;
    }
}
