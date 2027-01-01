package org.kylebeep.legacyconnector.compat.forestry.genetics;

import forestry.api.apiculture.genetics.BeeLifeStage;
import legacyconnector.v1_7_10.forestry.api.apiculture.EnumBeeChromosome;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Forestry 4's bees of an original world as Forestry CE's: genome, mate, age, generation, and whether it was analysed and pristine. */
public final class OldBees {
    private OldBees() {}

    /** The bee of that type saved in {@code tag}; null when it says anything nobody here knows, and then the old stack is kept as it is. */
    public static ItemStack stack(String type, int count, CompoundTag tag) {
        if (!known(tag.getCompound("Genome")) || tag.contains("Mate") && !known(tag.getCompound("Mate"))) return null;
        Bee bee = new Bee(new NBTTagCompound(tag.copy()));
        ItemStack out = ModernGenomes.toModern(bee).createStack(BeeLifeStage.valueOf(type));
        if (out.isEmpty()) return null;
        out.setCount(count);
        if (bee.getGeneration() > 0) generation(out, bee.getGeneration());
        return out;
    }

    @SuppressWarnings("unchecked")
    private static void generation(ItemStack stack, int generation) {
        var type = (DataComponentType<Integer>) BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.fromNamespaceAndPath("forestry", "bee_generation"));
        if (type != null) stack.set(type, generation);
    }

    /** Whether every allele of a saved genome is one this layer has, and its species are registered: a species of a missing mod is not replaced by another. */
    private static boolean known(CompoundTag genome) {
        ListTag chromosomes = genome.getList("Chromosomes", Tag.TAG_COMPOUND);
        boolean species = false;
        for (int i = 0; i < chromosomes.size(); i++) {
            CompoundTag c = chromosomes.getCompound(i);
            int slot = c.getByte("Slot");
            if (slot == EnumBeeChromosome.HUMIDITY.ordinal()) continue; // Forestry 4 had no use for it either
            for (String key : new String[] {"UID0", "UID1"}) {
                IAllele allele = LegacyAlleles.registry().getAllele(c.getString(key));
                if (allele == null) return false;
                if (slot != EnumBeeChromosome.SPECIES.ordinal()) continue;
                var id = ModernGenomes.speciesId(allele);
                if (id == null || ModernGenomes.type().getSpeciesSafe(id) == null) return false;
                species = true;
            }
        }
        return species;
    }
}
