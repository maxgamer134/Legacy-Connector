package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.Identifier;

/**
 * Forge 1.18.2's {@code IRegistryDelegate} ({@code block.delegate}, {@code item.delegate}; Forge 41 removed it for the entry's holder): the loader
 * renames the interface to this one and turns reads of an entry's {@code delegate} field into {@link RegistryNames1182#delegate(Object)}, one
 * delegate per entry. Like Forge's, a delegate is a Supplier of its entry and delegates are equal when their names are, so they keep working as map keys.
 */
public interface RegistryDelegate1182<T> extends java.util.function.Supplier<T> {
    @Override
    T get();

    Identifier name();

    Class<T> type();

    final class Holder<T> implements RegistryDelegate1182<T> {
        /** One delegate per entry, by identity (an entry's own {@code hashCode} may ask for its registry name, which may ask for its delegate). */
        private static final Map<Object, Holder<?>> ALL = new com.google.common.collect.MapMaker().weakKeys().makeMap();
        private final T entry;

        private Holder(T entry) {
            this.entry = entry;
        }

        static Holder<?> of(Object entry) {
            Objects.requireNonNull(entry, "delegate of null");
            return ALL.computeIfAbsent(entry, Holder::new);
        }

        @Override
        public T get() {
            return entry;
        }

        @Override
        public Identifier name() {
            return RegistryNames1182.getRegistryName(entry);
        }

        @Override
        @SuppressWarnings("unchecked")
        public Class<T> type() {
            return (Class<T>) entry.getClass();
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Holder<?> other)) return false;
            Identifier a = name();
            return a != null ? a.equals(other.name()) : entry == other.entry;
        }

        @Override
        public int hashCode() {
            Identifier a = name();
            return a != null ? a.hashCode() : System.identityHashCode(entry);
        }

        @Override
        public String toString() {
            return "RegistryDelegate[" + name() + "]";
        }
    }
}
