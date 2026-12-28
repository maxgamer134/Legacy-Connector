package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.MapMaker;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/**
 * The names of the layer's objects that stand for a feature, a structure feature or a state provider type an old version registered and 1.21.1 no longer has
 * ({@code Feature.DECORATED}, 1.14.4's plants and trees, 1.18.2's {@code StructureFeature.VILLAGE}). A mod asks a registry for the name of such a constant,
 * while it constructs too; in its version the game had named it before any mod. The registry of today knows the object under a name of the layer, or not at all.
 * Particle types: {@link EffectParticles1201}.
 */
public final class StandInNames {
    private static final Map<Object, Identifier> NAMES = new MapMaker().weakKeys().makeMap();

    private StandInNames() {}

    /** {@code object} stands for what an old version registered as {@code minecraft:path}. */
    public static <T> T named(T object, String path) {
        NAMES.put(object, Identifier.withDefaultNamespace(path));
        return object;
    }

    /** The old name of a value of one of these registries, null for every other value and registry. */
    public static Identifier of(Registry<?> registry, Object value) {
        if (value == null) return null;
        Object asked = registry;
        return asked == BuiltInRegistries.FEATURE || asked == BuiltInRegistries.STRUCTURE_TYPE || asked == BuiltInRegistries.BLOCKSTATE_PROVIDER_TYPE ? NAMES.get(value) : null;
    }
}
