package org.kylebeep.legacyconnector.mixin.compat;

import forestry.api.core.genetics.alleles.AllelePair;
import forestry.api.core.genetics.alleles.IChromosome;
import forestry.core.engine.genetics.Karyotype;
import java.util.Map;
import org.kylebeep.legacyconnector.compat.forestry.genetics.TreeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** PACK COMPAT (Forestry CE): the old genes of a tree named in a recipe, which is read before Forestry CE has any species to ask ({@link TreeHooks#complete}). */
@Pseudo
@Mixin(targets = "forestry.core.engine.genetics.Genome", remap = false)
public abstract class TreeGenomeEarlyMixin {
    @ModifyVariable(method = "sanitizeAlleles", at = @At("HEAD"), argsOnly = true, require = 0)
    private static Map<IChromosome<?>, AllelePair<?>> legacyconnector$oldGenes(Map<IChromosome<?>, AllelePair<?>> genome, Karyotype karyotype) {
        return TreeHooks.complete(genome, karyotype);
    }
}
