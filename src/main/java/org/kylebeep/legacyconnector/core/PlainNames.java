package org.kylebeep.legacyconnector.core;

import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Two versions of one mod run beside each other: the newer copy has the mod's namespace, the older one's content is under its unit id
 * ({@code bloodmagic_l1122:altar}). A command, data pack or script written for the older copy says {@code bloodmagic:altar}. Where the newer copy has nothing
 * of that name it leads to the older copy's entry, as it did when both copies registered plain names; a name both have is the newer copy's.
 */
public final class PlainNames {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/PlainNames");

    private PlainNames() {}

    /** The game's own registries, when all mods have registered. */
    public static void addAliases() {
        var units = UnitWorlds.units();
        if (units.isEmpty()) return;
        int added = 0;
        for (Registry<?> registry : BuiltInRegistries.REGISTRY) added += addAliases(registry, units);
        LOG.info("{} name(s) that only the older of two versions of a mod has lead to it: {}", added, units);
    }

    /** The registries that come with a world or from a server. */
    public static void addAliases(RegistryAccess access) {
        var units = UnitWorlds.units();
        if (units.isEmpty()) return;
        access.registries().forEach(entry -> addAliases(entry.value(), units));
    }

    /** {@code units}: namespace to the older copies' versions and unit ids. */
    static int addAliases(Registry<?> registry, Map<String, Map<String, String>> units) {
        int added = 0;
        for (var mod : units.entrySet()) {
            for (String unit : new java.util.TreeMap<>(mod.getValue()).values()) {
                for (Identifier id : java.util.List.copyOf(registry.keySet())) {
                    if (!id.getNamespace().equals(unit)) continue;
                    Identifier plain = Identifier.fromNamespaceAndPath(mod.getKey(), id.getPath());
                    if (!registry.resolve(plain).equals(plain) || registry.containsKey(plain)) continue; // the newer copy's, or a former name of its things
                    try {
                        registry.addAlias(plain, id);
                        added++;
                    } catch (RuntimeException e) {
                        LOG.warn("{} does not lead to {} in {}: {}", plain, id, registry.key().identifier(), e.toString());
                    }
                }
            }
        }
        return added;
    }

    /** Whether a plain name leads to {@code found} only because of this class: the newer copy has no such name. */
    static boolean leads(Identifier plain, Identifier found, Map<String, Map<String, String>> units) {
        return !plain.equals(found) && plain.getPath().equals(found.getPath()) && units.getOrDefault(plain.getNamespace(), Map.of()).containsValue(found.getNamespace());
    }
}
