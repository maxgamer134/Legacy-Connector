package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The height of the clouds and the glow of sunrise and sunset in the game's own dimensions, from a 1.7.10 or 1.12.2 mod's provider that took the place of the
 * game's, or from the mod's world type. At the answer itself: renderers that replace the game's ask the same object.
 */
@Mixin(DimensionSpecialEffects.class)
public abstract class ProviderSkyEffectsMixin {
    @ModifyReturnValue(method = "getCloudHeight", at = @At("RETURN"), require = 0)
    private float legacyconnector$providersClouds(float current) {
        if (!legacyconnector$here()) return current;
        float type = org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyLevelType1152.look(Minecraft.getInstance().level, "getCloudHeight", current);
        return LegacyDimensionEffects1122.replacedCloudHeight(LegacyDimensionEffects.replacedCloudHeight(type));
    }

    @ModifyReturnValue(method = "getSunriseColor", at = @At("RETURN"), require = 0)
    private float[] legacyconnector$providersSunrise(float[] current, float timeOfDay, float partialTick) {
        return !legacyconnector$here() ? current
                : LegacyDimensionEffects1122.replacedSunrise(LegacyDimensionEffects.replacedSunrise(current, timeOfDay, partialTick), timeOfDay, partialTick);
    }

    /** Whether these are the effects of the level the player is in. */
    @Unique
    private boolean legacyconnector$here() {
        var level = Minecraft.getInstance() == null ? null : Minecraft.getInstance().level;
        return level != null && level.effects() == (Object) this;
    }
}
