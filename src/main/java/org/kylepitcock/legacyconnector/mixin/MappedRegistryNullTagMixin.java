package org.kylepitcock.legacyconnector.mixin;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.tags.TagKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * {@code registry.getOrCreateTag(null)}: 1.20.1 stored a tag under a null key and its tag reload skipped it (it compared against a mutable map), so code that
 * asked for "no tag" (a Forge {@code Tier.getTag()} of null, for one) worked. 1.21.1's reload compares the stored keys against an immutable map, which throws
 * on the null key: no world could be created or joined. A null key now gets an empty tag that is not stored; the first such call per registry is logged with
 * its caller.
 */
@Mixin(MappedRegistry.class)
public abstract class MappedRegistryNullTagMixin {
    private static final Logger LOGGER = LoggerFactory.getLogger("LegacyConnector/Tags");
    private static final Set<Object> REPORTED = ConcurrentHashMap.newKeySet();

    @Inject(method = "getOrCreateTag", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$nullTag(TagKey<Object> key, CallbackInfoReturnable<HolderSet.Named<Object>> cir) {
        if (key != null) return;
        @SuppressWarnings("unchecked") MappedRegistry<Object> self = (MappedRegistry<Object>) (Object) this;
        if (REPORTED.add(self.key())) {
            LOGGER.warn("getOrCreateTag(null) on registry {}: answered with an empty tag that is not stored (1.21.1 cannot reload a null tag key)", self.key().location(),
                    new Throwable("caller"));
        }
        cir.setReturnValue(HolderSet.emptyNamed(self.holderOwner(), null));
    }
}
