package org.kylebeep.legacyconnector.compat.forestry.genetics;

import forestry.api.arboriculture.genetics.TreeLifeStage;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** Forestry 4's saplings and pollen of an original world as Forestry CE's: genome, mate, and whether it was analysed. */
public final class OldTrees {
    private OldTrees() {}

    /** The sapling or pollen saved in {@code tag}; null when it says anything nobody here knows, and then the old stack is kept as it is. */
    public static ItemStack stack(String type, int count, CompoundTag tag) {
        if (TreeRoot.INSTANCE == null || !known(tag.getCompound("Genome")) || tag.contains("Mate") && !known(tag.getCompound("Mate"))) return null;
        ItemStack out = ModernTrees.toModern(new TreeIndividual(new NBTTagCompound(tag.copy()))).createStack(TreeLifeStage.valueOf(type));
        if (out.isEmpty()) return null;
        out.setCount(count);
        return out;
    }

    /** Whether every allele of a saved genome is one this layer has, on its chromosome, and its species are registered. */
    private static boolean known(CompoundTag genome) {
        ListTag chromosomes = genome.getList("Chromosomes", Tag.TAG_COMPOUND);
        boolean species = false;
        for (int i = 0; i < chromosomes.size(); i++) {
            CompoundTag c = chromosomes.getCompound(i);
            int slot = c.getByte("Slot");
            if (slot < 0 || slot >= TreeGenome.TYPES.length) return false;
            for (String key : new String[] {"UID0", "UID1"}) {
                IAllele allele = LegacyAlleles.registry().getAllele(c.getString(key));
                if (allele == null || !TreeGenome.fits(TreeGenome.TYPES[slot], allele)) return false;
                if (slot != EnumTreeChromosome.SPECIES.ordinal()) continue;
                if (ModernTrees.type().getSpeciesSafe(ModernTrees.speciesId(allele)) == null) return false;
                species = true;
            }
        }
        return species;
    }
}
