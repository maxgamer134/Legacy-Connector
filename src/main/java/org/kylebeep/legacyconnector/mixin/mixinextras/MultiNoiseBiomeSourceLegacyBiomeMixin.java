package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.kylebeep.legacyconnector.core.worldgen.BiomeVariants;
import org.kylebeep.legacyconnector.core.worldgen.CopiedBiomeSource;
import org.kylebeep.legacyconnector.core.worldgen.LayerConversions;
import org.kylebeep.legacyconnector.core.worldgen.OldBiomeMap;
import org.kylebeep.legacyconnector.core.worldgen.OwnBiomePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Legacy biomes in the overworld replace the biome the source (or a mod's change to it, TerraBlender's regions included) chose: without TerraBlender the
 * other versions' ({@link OwnBiomePlacement}), then the old biome map's ({@link OldBiomeMap}). Last a place may get a variant of its biome
 * ({@link BiomeVariants}), or what a mod's old biome layer makes of the game's own ({@link LayerConversions}).
 */
@Mixin(MultiNoiseBiomeSource.class)
public abstract class MultiNoiseBiomeSourceLegacyBiomeMixin implements CopiedBiomeSource {
    /** Set when a source is made; a clone of it keeps this. */
    @Unique
    private final Object legacyconnector$original = this;

    @Override
    public Object legacyconnector$original() {
        return legacyconnector$original;
    }

    @WrapMethod(method = "getNoiseBiome(IIILnet/minecraft/world/level/biome/Climate$Sampler;)Lnet/minecraft/core/Holder;")
    private Holder<Biome> legacyconnector$placeLegacyBiomes(int x, int y, int z, Climate.Sampler sampler, Operation<Holder<Biome>> original) {
        MultiNoiseBiomeSource source = (MultiNoiseBiomeSource) (Object) this;
        Holder<Biome> own = OwnBiomePlacement.replace(source, original.call(x, y, z, sampler), x, y, z, sampler);
        Holder<Biome> placed = BiomeVariants.apply(source, OldBiomeMap.replace(source, own, x, y, z, sampler), x, y, z, sampler);
        return LayerConversions.replace(source, placed, x, z);
    }
}
