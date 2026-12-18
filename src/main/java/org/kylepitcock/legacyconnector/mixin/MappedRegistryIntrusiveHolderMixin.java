package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.MappedRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A Forge 1.20.1 mod may construct items and blocks while it is constructed (static initializers such as AE2's {@code AEItems}) and register them
 * later; Forge's registries were open at that time. NeoForge 1.21.1 constructs mods with the item/block registries frozen, where vanilla's
 * {@code createIntrusiveHolder} throws "Registry is already frozen". The holder map still exists (NeoForge keeps it), the registration that follows
 * takes the holder out of it, so only the frozen check is skipped, and only when the construction comes from a translated legacy jar: everything else
 * keeps vanilla's check (the stack is only inspected on the frozen path).
 * <p>Mods are constructed in parallel, so two of them can build items at once; the holder map is a plain {@code IdentityHashMap}, and two puts at once
 * corrupted it (the freeze then failed over "-1" unregistered objects). Making a holder is serialized per registry.
 */
@Mixin(MappedRegistry.class)
public abstract class MappedRegistryIntrusiveHolderMixin {
    @WrapOperation(method = "createIntrusiveHolder", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/MappedRegistry;validateWrite()V"), require = 0)
    private void legacyconnector$validateUnlessLegacyConstruction(MappedRegistry<?> self, Operation<Void> original) {
        if (self.frozen && org.kylepitcock.legacyconnector.util.LegacyCallers.calledFromTranslatedJar()) {
            return;
        }
        original.call(self);
    }

    @WrapMethod(method = "createIntrusiveHolder", require = 0)
    private net.minecraft.core.Holder.Reference<?> legacyconnector$oneAtATime(Object value, Operation<net.minecraft.core.Holder.Reference<?>> original) {
        synchronized (this) {
            return original.call(value);
        }
    }

    /** Notes the object for {@link org.kylepitcock.legacyconnector.v1_20_1.StandInOrphans1201} while a deferred entry's supplier runs. */
    @Inject(method = "createIntrusiveHolder", at = @At("HEAD"), require = 0)
    private void legacyconnector$noteBuilt(Object value, CallbackInfoReturnable<?> ci) {
        org.kylepitcock.legacyconnector.v1_20_1.StandInOrphans1201.noteHolder(value);
    }

    /**
     * Legacy mods construct in parallel (FML's mod loading workers), and each block or item they make there adds its holder to the registry's
     * holder map, a plain {@code IdentityHashMap}: two threads at once lost entries, and the later registration failed with "Missing intrusive
     * holder". Adding to the map is serialized on the map (registration runs on one thread afterwards).
     */
    @WrapOperation(method = "createIntrusiveHolder", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"), require = 0)
    private Object legacyconnector$serializeHolderMap(java.util.Map<Object, Object> map, Object key, java.util.function.Function<Object, Object> make,
            Operation<Object> original) {
        synchronized (map) {
            boolean fresh = !map.containsKey(key);
            Object holder = original.call(map, key, make);
            // built by a legacy jar while the registry is closed (mod construction): remember which version's jar built it, for the report at freeze
            if (fresh && ((MappedRegistry<?>) (Object) this).frozen) org.kylepitcock.legacyconnector.util.LegacyCallers.noteBuilt(key);
            return holder;
        }
    }
}
