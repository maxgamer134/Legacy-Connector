package org.kylebeep.legacyconnector.api.internal;

import java.util.Set;
import java.util.TreeSet;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.api.LegacyVersion;
import org.kylebeep.legacyconnector.core.LegacyMods;

/**
 * Which registry namespaces belong to which legacy version. Forge 1.20.1 mods are not in {@link LegacyMods} (they are ordinary NeoForge
 * mods after the in-place remap); the loader hands their ids over in a system property that {@code Forge1201Runtime} parses.
 */
public final class InPlaceMods {
    private InPlaceMods() {}

    /** The mod ids of the translated Forge 1.20.1 mods (sorted); empty when there are none. */
    public static Set<String> ids() {
        return new TreeSet<>(org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds());
    }

    public static boolean isInPlaceNamespace(String namespace) {
        return org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(namespace);
    }

    /** {@link #isInPlaceNamespace}, and the namespace of the content of a mod whose own id is another one here (one that is renamed because its id is reserved). */
    public static boolean isContentNamespace(String namespace) {
        if (isInPlaceNamespace(namespace)) return true;
        java.util.Set<String> all = contentNamespaces;
        if (all == null) {
            var mods = net.neoforged.fml.ModList.get();
            if (mods == null) return false; // not known yet: do not keep the answer
            contentNamespaces = all = org.kylebeep.legacyconnector.v1_20_1.migrate.MissingMappings1201.contentNamespaces(
                    org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds(), legacyconnector.v1_20_1.ForgeApi1201::originalNamespace, mods::isLoaded);
        }
        return all.contains(namespace);
    }

    private static volatile java.util.Set<String> contentNamespaces;

    public static boolean isInPlace(ResourceLocation id) {
        return id != null && isInPlaceNamespace(id.getNamespace());
    }

    private static volatile java.util.Map<String, LegacyVersion> byNamespace;

    /** The legacy version of the mod that owns a registry namespace, empty for vanilla and modern mods. */
    public static java.util.Optional<LegacyVersion> versionOfNamespace(String namespace) {
        if (isInPlaceNamespace(namespace)) return java.util.Optional.of(LegacyVersion.V1_20_1);
        java.util.Map<String, LegacyVersion> map = byNamespace;
        if (map == null) {
            var all = LegacyMods.all();
            if (all.isEmpty()) return java.util.Optional.empty(); // not discovered yet: do not cache
            map = new java.util.HashMap<>();
            for (var m : all) {
                var v = LegacyVersion.byId(m.version);
                if (v.isPresent()) map.put(m.modernId, v.get());
            }
            byNamespace = map;
        }
        return java.util.Optional.ofNullable(map.get(namespace));
    }
}
