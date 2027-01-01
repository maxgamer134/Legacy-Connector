package org.embeddedt.embeddium.api.options;

/** Stand-in for Embeddium's class of this name (1.0.15). */
public record OptionIdentifier<T>(String modId, String path) {
    public static final OptionIdentifier<Void> EMPTY = create("", "");

    public static OptionIdentifier<Void> create(String modId, String path) {
        return new OptionIdentifier<>(modId, path);
    }
}
