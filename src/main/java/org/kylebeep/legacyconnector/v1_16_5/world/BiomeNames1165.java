package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.core.VanillaBiomeIds;

/**
 * A 1.16 mod looking a vanilla biome up by name ({@code registry.getOptional(new Identifier("minecraft:snowy_tundra"))}, a biome list in its own
 * data files): 1.18 renamed many vanilla biomes, so a name the registry does not know is asked again under the 1.21.1 name from the shared table
 * ({@link VanillaBiomeIds}). A biome 1.18 removed without a successor stays absent, as does every other name; other registries are not touched.
 */
public final class BiomeNames1165 {
    private BiomeNames1165() {
    }

    /** {@code registry.getOptional(id)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Optional getOptional(Registry registry, Identifier id) {
        Optional found = org.kylebeep.legacyconnector.v1_20_1.migrate.EffectParticles1201.registryGetOptional(registry, id);
        if (found.isPresent()) return found;
        Identifier current = current(registry, id);
        return current == null ? found : registry.getOptional(current);
    }

    /** {@code registry.get(id)}. */
    public static Object get(Registry<?> registry, Identifier id) {
        Object found = org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat.registryGet(registry, id);
        if (found != null) return found;
        Identifier current = current(registry, id);
        return current == null ? null : registry.getValue(current);
    }

    /** {@code registry.containsKey(id)}. */
    public static boolean containsKey(Registry<?> registry, Identifier id) {
        if (org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat.registryContainsKey(registry, id)) return true;
        Identifier current = current(registry, id);
        return current != null && registry.containsKey(current);
    }

    /** The text of an id a mod just asked a biome for (loader {@code OldBiomeNames1171Pass}): the name the biome had in 1.16 and 1.17; null for a biome without a name. */
    public static String oldString(Identifier id) {
        return id == null ? null : VanillaBiomeIds.old(id.toString(), false);
    }

    /** {@link #oldString} for {@code id.getPath()}. */
    public static String oldPath(Identifier id) {
        return path(id, false);
    }

    /** {@link #oldString} as 1.14 and 1.15 had it (the Nether's biome was {@code minecraft:nether}). */
    public static String oldString1152(Identifier id) {
        return id == null ? null : VanillaBiomeIds.old(id.toString(), true);
    }

    /** {@link #oldPath} as 1.14 and 1.15 had it. */
    public static String oldPath1152(Identifier id) {
        return path(id, true);
    }

    private static String path(Identifier id, boolean nether) {
        String old = VanillaBiomeIds.old(id.toString(), nether);
        return old.substring(old.indexOf(':') + 1);
    }

    /** The 1.21.1 name of a renamed vanilla biome name looked up in a biome registry, else null. */
    static Identifier current(Registry<?> registry, Identifier id) {
        return Registries.BIOME.equals(registry.key()) ? currentName(id) : null;
    }

    /** The 1.21.1 name of a renamed vanilla biome name, else null. */
    public static Identifier currentName(Identifier id) {
        if (id == null || !"minecraft".equals(id.getNamespace())) return null;
        String name = id.toString();
        String current = VanillaBiomeIds.current(name);
        return current == null || current.equals(name) ? null : Identifier.parse(current);
    }
}
