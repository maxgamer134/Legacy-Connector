package org.kylebeep.legacyconnector.v1_15_2.migrate;

import org.kylebeep.legacyconnector.v1_20_1.migrate.ObjectNames1201;

/**
 * The text of an object in 1.14 and 1.15 code ({@code Object.toString()}, {@code String.valueOf(Object)}): a jigsaw element answers its 1.15 text
 * ({@link PoolElementText1152}), anything else what {@link ObjectNames1201} answers. As there, this runs in every legacy class, mixin config plugins
 * included, so it names no game class: an element is recognised by the name of a class in its class's superclass chain.
 */
public final class PoolElementNames1152 {
    private PoolElementNames1152() {}

    private static final String ELEMENT = "net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement";

    private static final ClassValue<Boolean> IS_ELEMENT = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                if (c.getName().equals(ELEMENT)) return true;
            }
            return false;
        }
    };

    public static String objectName(Object object) {
        return object != null && IS_ELEMENT.get(object.getClass()) ? PoolElementText1152.text(object) : ObjectNames1201.objectName(object);
    }

    public static String stringOf(Object object) {
        return object == null ? "null" : objectName(object);
    }

    /** {@code builder.append(object)}, which is what Java 8's string concatenation is. */
    public static StringBuilder append(StringBuilder builder, Object object) {
        return builder.append(stringOf(object));
    }

    public static StringBuffer append(StringBuffer buffer, Object object) {
        return buffer.append(stringOf(object));
    }
}
