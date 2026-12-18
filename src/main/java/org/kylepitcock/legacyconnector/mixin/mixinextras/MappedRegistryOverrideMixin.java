package org.kylepitcock.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.RegistryOverrides1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A vanilla entry a legacy mod overrode ({@link RegistryOverrides1201}): the replaced object, still held by vanilla statics, answers its old key, id and
 * holder, and the holder of a replaced intrusive entry gets the tags of the entry that took its name. Only lookups that found nothing are retried.
 */
@Mixin(MappedRegistry.class)
public abstract class MappedRegistryOverrideMixin {
    @ModifyReturnValue(method = "getKey", at = @At("RETURN"), require = 0)
    private ResourceLocation legacyconnector$replacedKey(ResourceLocation found, Object value) {
        if (found != null || !RegistryOverrides1201.any()) return found;
        ResourceKey<?> key = mine(value);
        return key == null ? null : key.location();
    }

    @ModifyReturnValue(method = "getResourceKey", at = @At("RETURN"), require = 0)
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Optional legacyconnector$replacedResourceKey(Optional found, Object value) {
        if (found.isPresent() || !RegistryOverrides1201.any()) return found;
        ResourceKey<?> key = mine(value);
        return key == null ? found : Optional.of(key);
    }

    @ModifyReturnValue(method = "getId(Ljava/lang/Object;)I", at = @At("RETURN"), require = 0)
    @SuppressWarnings({"unchecked", "rawtypes"})
    private int legacyconnector$replacedId(int found, Object value) {
        if (found >= 0 || !RegistryOverrides1201.any()) return found;
        ResourceKey key = mine(value);
        return key == null ? found : ((Registry) (Object) this).getId(key);
    }

    @ModifyReturnValue(method = "wrapAsHolder", at = @At("RETURN"), require = 0)
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Holder legacyconnector$replacedHolder(Holder found, Object value) {
        if (found instanceof Holder.Reference || !RegistryOverrides1201.any()) return found;
        ResourceKey key = mine(value);
        if (key == null) return found;
        return (Holder) ((Registry) (Object) this).getHolder(key).map(h -> (Holder) h).orElse(found);
    }

    @Inject(method = "bindTags", at = @At("TAIL"), require = 0)
    private void legacyconnector$replacedTags(Map<?, ?> tags, CallbackInfo ci) {
        if (RegistryOverrides1201.any()) RegistryOverrides1201.afterBindTags((Registry<?>) (Object) this);
    }

    /** The key {@code value} had in this registry before a mod replaced it, or null. */
    private ResourceKey<?> mine(Object value) {
        ResourceKey<?> key = RegistryOverrides1201.oldKey(value);
        return key != null && key.isFor(((MappedRegistry<?>) (Object) this).key()) ? key : null;
    }
}
