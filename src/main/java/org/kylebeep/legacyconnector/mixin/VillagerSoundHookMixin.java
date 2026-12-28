package org.kylebeep.legacyconnector.mixin;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.npc.villager.Villager;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesMobs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook site (generic, {@code CoremodSitesMobs.VILLAGER_SOUND}): 1.7.10 coremods changed the sound names a villager returned
 * ({@code getLivingSound}, {@code getHurtSound}, {@code getDeathSound}; null: silent). Their place is the end of the modern sound getters, with the
 * legacy name of the sound the game chose. A no-op without such a hook.
 */
@CoremodHook
@Mixin(Villager.class)
public abstract class VillagerSoundHookMixin {
    @Inject(method = "getAmbientSound", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$coremodVillagerAmbient(CallbackInfoReturnable<SoundEvent> cir) {
        if (CoremodSitesMobs.VILLAGER_SOUND.listed()) legacyconnector$apply(cir);
    }

    @Inject(method = "getHurtSound", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$coremodVillagerHurt(DamageSource source, CallbackInfoReturnable<SoundEvent> cir) {
        if (CoremodSitesMobs.VILLAGER_SOUND.listed()) legacyconnector$apply(cir);
    }

    @Inject(method = "getDeathSound", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$coremodVillagerDeath(CallbackInfoReturnable<SoundEvent> cir) {
        if (CoremodSitesMobs.VILLAGER_SOUND.listed()) legacyconnector$apply(cir);
    }

    private void legacyconnector$apply(CallbackInfoReturnable<SoundEvent> cir) {
        SoundEvent sound = cir.getReturnValue();
        SoundEvent changed = CoremodSitesMobs.villagerSound((Villager) (Object) this, sound);
        if (changed != sound) cir.setReturnValue(changed);
    }
}
