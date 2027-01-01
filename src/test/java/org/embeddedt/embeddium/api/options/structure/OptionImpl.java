package org.embeddedt.embeddium.api.options.structure;

import org.embeddedt.embeddium.api.options.OptionIdentifier;

/** Stand-in for Embeddium's class of this name (1.0.15): building an option without an id throws. */
public class OptionImpl {
    public final OptionIdentifier<?> id;

    private OptionImpl(OptionIdentifier<?> id) {
        this.id = id;
    }

    public static <S, T> Builder<S, T> createBuilder(Class<T> type, OptionStorage<S> storage) {
        return new Builder<>(type, storage);
    }

    public static class Builder<S, T> {
        public final Class<T> type;
        public final OptionStorage<S> storage;
        private OptionIdentifier<T> id;

        private Builder(Class<T> type, OptionStorage<S> storage) {
            this.type = type;
            this.storage = storage;
        }

        public Builder<S, T> setId(OptionIdentifier<T> id) {
            this.id = id;
            return this;
        }

        public OptionImpl build() {
            if (id == null) throw new IllegalStateException("Must provide ID for option");
            return new OptionImpl(id);
        }
    }
}
