package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.kylebeep.legacyconnector.core.degraded.Degraded;

/**
 * 1.16's {@code RandomRanges.GENERATORS} (Mojang: {@code RandomIntGenerators.GENERATORS}): the loot range types by id, which a mod extended with its
 * own range class (read through a static {@code @Accessor}, so loot tables of its data name {@code "type": "<mod>:<name>"}). 1.17 made loot numbers
 * number providers of a registry, and a 1.16 range class has none of their methods, so a type added here cannot be read; it is reported, and the
 * mod's setup goes on (the accessor of a map that no longer exists stopped it there, before its structures and features were set up). The game's
 * own three 1.16 types (constant, uniform, binomial) are 1.21.1's.
 */
public final class LootRanges1165 {
    private LootRanges1165() {}

    private static final Map<Object, Object> GENERATORS = new ConcurrentHashMap<>() {
        @Override
        public Object put(Object id, Object type) {
            report(id, type);
            return super.put(id, type);
        }

        @Override
        public Object putIfAbsent(Object id, Object type) {
            report(id, type);
            return super.putIfAbsent(id, type);
        }
    };

    /**
     * 1.16's {@code RandomIntGenerator.CONSTANT}, {@code UNIFORM} and {@code BINOMIAL} (ids of the three range types; the interface became
     * {@code NumberProvider} in 1.17, without them): the id of the same 1.21.1 number provider type.
     */
    public static net.minecraft.resources.Identifier typeId(String name) {
        return net.minecraft.resources.Identifier.withDefaultNamespace(name.toLowerCase(java.util.Locale.ROOT));
    }

    /** The map a mod's {@code RandomRanges.GENERATORS} reads and writes. */
    public static Map<Object, Object> generators() {
        return GENERATORS;
    }

    private static void report(Object id, Object type) {
        String ns = String.valueOf(id);
        int colon = ns.indexOf(':');
        String owner = colon > 0 ? ns.substring(0, colon) : "minecraft";
        Degraded.note(Degraded.Category.LEGACY_CALL, owner, "loot range type " + id,
                "loot range type " + id + " (" + (type instanceof Class<?> c ? c.getName() : String.valueOf(type))
                        + ", 1.16 RandomRanges): 1.21.1 loot numbers are number providers; loot tables naming this type cannot be read");
    }
}
