package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.DimensionSpecialEffects;
import org.kylebeep.legacyconnector.v1_15_2.world.DimensionEffects1152;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A level of a 1.13 to 1.15 mod's dimension is drawn as its {@code Dimension} says ({@link DimensionEffects1152}: fog, sunrise, its own sky and clouds). The
 * game picks a level's effects in its constructor by the dimension type's name, before the mod's dimension object of that level can be asked.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelDimensionEffects1152Mixin {
    @Shadow
    @Final
    @Mutable
    private DimensionSpecialEffects effects;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void legacyconnector$dimensionsOwnEffects(CallbackInfo ci) {
        DimensionSpecialEffects own = DimensionEffects1152.of((ClientLevel) (Object) this);
        if (own != null) effects = own;
    }
}
