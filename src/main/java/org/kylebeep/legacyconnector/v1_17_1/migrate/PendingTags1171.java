package org.kylebeep.legacyconnector.v1_17_1.migrate;

import java.util.Collection;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.kylebeep.legacyconnector.core.event.GuardedReloadListeners;

/**
 * The tags the latest data reload loaded, as NeoForge's condition context serves them. 1.16 and 1.17 swapped the global tag collections before
 * recipes were parsed, so a mod's recipe serializer could look a tag up by name (Forge 36 custom tag types too); 1.21.1 binds tags to the registries
 * only once the whole reload is done, so until then the registries answer nothing and the legacy lookups read this instead.
 */
final class PendingTags1171 {
    private PendingTags1171() {
    }

    /** The loaded tags of {@code registry} by name; empty before the first reload or before this reload's tags are loaded. */
    static <T> Map<Identifier, Collection<Holder<T>>> of(ResourceKey<? extends Registry<T>> registry) {
        return of(GuardedReloadListeners.reloadContext(), registry);
    }

    static <T> Map<Identifier, Collection<Holder<T>>> of(ICondition.IContext context, ResourceKey<? extends Registry<T>> registry) {
        if (context == null) return Map.of();
        try {
            Map<Identifier, Collection<Holder<T>>> tags = context.getAllTags(registry);
            return tags != null ? tags : Map.of();
        } catch (RuntimeException e) {
            return Map.of(); // "Tags have not been loaded yet": asked before the tag loader finished
        }
    }

    /** Whether {@code value} is in the loaded tag, or null when this reload loaded no tag of that name. */
    static <T> Boolean contains(ResourceKey<? extends Registry<T>> registry, Identifier name, T value) {
        Collection<Holder<T>> holders = of(registry).get(name);
        if (holders == null) return null;
        for (Holder<T> h : holders) if (h.isBound() && h.value() == value) return true;
        return false;
    }
}
