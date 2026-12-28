package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyArmorMaterial;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round6Compat;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.20.1's instance {@code ArmorTrim.getColorPaletteSuffix(armorMaterial)}, put back so that 1.20.1 mods' injections into it have a target ({@code E} row
 * of {@code mixin-targets.tsv}; a library answers its own trim materials' palettes for some armor there, reading the trim). It answers what 1.21.1's static
 * {@code getColorPaletteSuffix(trimMaterial, armorMaterial)} answers. 1.20.1 built the trim textures from it; 1.21.1 builds them in lambdas without the
 * trim, so {@code innerTexture} / {@code outerTexture} ask it here and, only when an injection changed the answer, build the texture with that suffix the
 * way 1.21.1 does (same path), else leave 1.21.1's memoized answer alone.
 */
@Mixin(value = ArmorTrim.class, priority = 100)
public abstract class ArmorTrimPaletteLegacy1201Mixin {
    @Shadow
    @Final
    private Holder<TrimPattern> pattern;

    private String getColorPaletteSuffix(LegacyArmorMaterial armorMaterial) {
        return Round6Compat.trimPaletteSuffix((ArmorTrim) (Object) this, armorMaterial);
    }

    /** The put-back's answer when an injection made it differ from 1.21.1's, else null. */
    private String legacyconnector$changedSuffix(Holder<ArmorMaterial> armorMaterial) {
        LegacyArmorMaterial legacy = ArmorCompat.material(armorMaterial);
        if (legacy == null) return null;
        String asked = getColorPaletteSuffix(legacy);
        return asked == null || asked.equals(Round6Compat.trimPaletteSuffix((ArmorTrim) (Object) this, legacy)) ? null : asked;
    }

    @Inject(method = "innerTexture", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$innerTexture(Holder<ArmorMaterial> armorMaterial, CallbackInfoReturnable<Identifier> cir) {
        String s = legacyconnector$changedSuffix(armorMaterial);
        if (s != null) cir.setReturnValue(pattern.value().assetId().withPath(p -> "trims/models/armor/" + p + "_leggings_" + s));
    }

    @Inject(method = "outerTexture", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$outerTexture(Holder<ArmorMaterial> armorMaterial, CallbackInfoReturnable<Identifier> cir) {
        String s = legacyconnector$changedSuffix(armorMaterial);
        if (s != null) cir.setReturnValue(pattern.value().assetId().withPath(p -> "trims/models/armor/" + p + "_" + s));
    }
}
