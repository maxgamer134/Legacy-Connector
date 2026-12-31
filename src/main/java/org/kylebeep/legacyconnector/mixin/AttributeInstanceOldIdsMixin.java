package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.kylebeep.legacyconnector.core.OldModifierIds;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A hosted mod finds the modifier it saved in an older world, which has the game's id for its UUID now ({@link OldModifierIds}). The modifier keeps that id:
 * one that comes from worn equipment is taken away by it, and a mod of today may look for it.
 */
@Mixin(AttributeInstance.class)
public abstract class AttributeInstanceOldIdsMixin {
    @Shadow
    @Final
    private Map<ResourceLocation, AttributeModifier> modifierById;

    @Shadow
    @Final
    private Map<ResourceLocation, AttributeModifier> permanentModifiers;

    @Shadow
    public abstract boolean removeModifier(ResourceLocation id);

    @ModifyReturnValue(method = "getModifier", at = @At("RETURN"))
    private AttributeModifier legacyconnector$getOld(AttributeModifier found, ResourceLocation id) {
        if (found != null) return found;
        ResourceLocation old = OldModifierIds.upgraded(modifierById, id);
        return old == null ? null : modifierById.get(old);
    }

    @ModifyReturnValue(method = "hasModifier", at = @At("RETURN"))
    private boolean legacyconnector$hasOld(boolean found, ResourceLocation id) {
        return found || OldModifierIds.upgraded(modifierById, id) != null;
    }

    @ModifyReturnValue(method = "removeModifier(Lnet/minecraft/resources/ResourceLocation;)Z", at = @At("RETURN"))
    private boolean legacyconnector$removeOld(boolean removed, ResourceLocation id) {
        ResourceLocation old = OldModifierIds.upgraded(removed ? permanentModifiers : modifierById, id);
        return old == null ? removed : removeModifier(old) || removed;
    }

    /** The saved one and a new one of the same UUID were never there together. */
    @Inject(method = {"addModifier", "addOrUpdateTransientModifier"}, at = @At("HEAD"))
    private void legacyconnector$replaceOld(AttributeModifier modifier, CallbackInfo ci) {
        ResourceLocation old = OldModifierIds.upgraded(permanentModifiers, modifier.id());
        if (old != null) removeModifier(old);
    }

    /** An earlier build of the layer let the mod add its modifier a second time, and both were saved: the mod's newer one stays. */
    @Inject(method = "load", at = @At("RETURN"))
    private void legacyconnector$dropDoubled(CompoundTag nbt, CallbackInfo ci) {
        if (permanentModifiers.size() < 2) return;
        for (ResourceLocation id : List.copyOf(permanentModifiers.keySet())) {
            ResourceLocation old = OldModifierIds.upgraded(permanentModifiers, id);
            if (old != null) removeModifier(old);
        }
    }
}
