package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;

/**
 * A custom stat the layer registered ahead for a legacy mod ({@code CustomStats1201}: the stat registry is frozen by the time legacy mods make their
 * stats in common setup) that the mod then registers itself, the way its version did ({@code Registry.register(Registry.CUSTOM_STAT, id, id)} next to
 * {@code Stats.CUSTOM.get(id)}): the entry is already the very id, so the registration answers it instead of failing on the duplicate (or on the frozen
 * registry). Any other value, and every other registry, keeps vanilla's checks.
 */
@Mixin(MappedRegistry.class)
public abstract class CustomStatReregisterMixin<T> {
    @WrapMethod(method = "register(Lnet/minecraft/resources/ResourceKey;Ljava/lang/Object;Lnet/minecraft/core/RegistrationInfo;)Lnet/minecraft/core/Holder$Reference;",
            require = 0)
    @SuppressWarnings("unchecked")
    private Holder.Reference<T> legacyconnector$statRegisteredAhead(ResourceKey<T> key, T value, RegistrationInfo info, Operation<Holder.Reference<T>> original) {
        MappedRegistry<T> self = (MappedRegistry<T>) (Object) this;
        if (value instanceof Identifier id && self.key().equals(Registries.CUSTOM_STAT) && id.equals(key.location())) {
            var present = self.getHolder(key);
            if (present.isPresent() && id.equals(present.get().value())) return present.get();
        }
        return original.call(key, value, info);
    }
}
