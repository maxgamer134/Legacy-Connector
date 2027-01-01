package org.embeddedt.embeddium.api.options.structure;

import org.embeddedt.embeddium.api.options.OptionIdentifier;

/** Stand-in for Embeddium's class of this name (1.0.15): building a group without an id throws. */
public class OptionGroup {
    public final OptionIdentifier<Void> id;

    private OptionGroup(OptionIdentifier<Void> id) {
        this.id = id;
    }

    public static Builder createBuilder() {
        return new Builder();
    }

    public static class Builder {
        private OptionIdentifier<Void> id;

        public Builder setId(OptionIdentifier<Void> id) {
            this.id = id;
            return this;
        }

        public OptionGroup build() {
            if (id == null) throw new IllegalStateException("Must provide ID for OptionGroup");
            return new OptionGroup(id);
        }
    }
}
