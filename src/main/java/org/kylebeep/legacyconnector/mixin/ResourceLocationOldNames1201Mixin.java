package org.kylebeep.legacyconnector.mixin;

import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Up to 1.20.1 the game's own registration helpers taking a name ({@code Attributes.register(String, Attribute)}, {@code MobEffects}, {@code Potions},
 * {@code SoundEvents}, {@code MemoryModuleType}, the tag classes, ...) parsed it, {@code new Identifier(name)}, so {@code mod:name} kept its
 * namespace, and mods call them through a shadow or an invoker (step-height-entity-attribute, inside Bewitchment). 1.21's helpers all build
 * {@code minecraft:<name>} with {@code withDefaultNamespace}, which throws on the colon: the mod's static initialiser failed, its attribute stayed null
 * and every living entity's attributes with it. A name with a colon can only be such a name (a path never holds one), so it is parsed; every other name,
 * and every call that worked, is untouched. {@code StatsCustomNamespaceMixin} stays for the late registration of custom stats.
 */
@Mixin(Identifier.class)
public abstract class ResourceLocationOldNames1201Mixin {
    @Inject(method = "withDefaultNamespace", at = @At("HEAD"), cancellable = true)
    private static void legacyconnector$parseNamespacedName(String name, CallbackInfoReturnable<Identifier> cir) {
        if (name.indexOf(Identifier.NAMESPACE_SEPARATOR) >= 0) cir.setReturnValue(Identifier.parse(name));
    }
}
