package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.StatType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * A custom stat looked up with an id object of the mod's own ({@code Stats.CUSTOM.get(id, formatter)} after the mod registered {@code id} itself): the
 * stat registry finds its values by identity, and when the layer registered the stat ahead ({@code CustomStats1201}) the registered object is another
 * one, equal to the mod's. The lookup takes the registered object; any id that is not registered, and every other stat type, is left as it is.
 */
@Mixin(StatType.class)
public abstract class StatTypeCanonicalCustomMixin<T> {
    @Shadow
    public abstract Registry<T> getRegistry();

    @ModifyVariable(method = {"get(Ljava/lang/Object;Lnet/minecraft/stats/StatFormatter;)Lnet/minecraft/stats/Stat;", "get(Ljava/lang/Object;)Lnet/minecraft/stats/Stat;",
            "contains(Ljava/lang/Object;)Z"}, at = @At("HEAD"), argsOnly = true, require = 0)
    @SuppressWarnings("unchecked")
    private T legacyconnector$registeredCustomId(T value) {
        if (value instanceof Identifier id && getRegistry() == net.minecraft.core.registries.BuiltInRegistries.CUSTOM_STAT) {
            return (T) org.kylebeep.legacyconnector.v1_20_1.migrate.CustomStats1201.canonical(id);
        }
        return value;
    }
}
