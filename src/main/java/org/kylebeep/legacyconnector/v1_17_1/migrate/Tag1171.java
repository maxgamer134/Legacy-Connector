package org.kylebeep.legacyconnector.v1_17_1.migrate;

import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.resources.Identifier;

/**
 * Minecraft 1.17's {@code net.minecraft.tags.Tag}: a set of registry values. 1.18 replaced it by {@code TagKey} (a name the registry resolves), so
 * forward stage A2 renames the interface here ({@code forward/1.17.1/mc-classes.tsv}). The tags a mod gets from the game are {@link NamedTag1171}s,
 * read from the host registry's tag of the same name; a mod's own implementation (a fixed set, {@link #fromSet}) works as before.
 */
public interface Tag1171<T> {
    boolean contains(T value);

    List<T> getValues();

    default T getRandomElement(Random random) {
        List<T> values = getValues();
        return values.get(random.nextInt(values.size()));
    }

    /** 1.17 and 1.18's {@code Tag.empty()}: a tag without values. */
    static <T> Tag1171<T> empty() {
        return fromSet(Set.of());
    }

    /** 1.17's {@code Tag.fromSet}: a tag of exactly these values. */
    static <T> Tag1171<T> fromSet(Set<T> values) {
        List<T> list = List.copyOf(values);
        return new Tag1171<>() {
            @Override
            public boolean contains(T value) {
                return values.contains(value);
            }

            @Override
            public List<T> getValues() {
                return list;
            }
        };
    }

    /**
     * 1.16 and 1.17's {@code Tag.codec(Supplier<TagCollection<T>>)}: a tag written as its name, read from the collection the supplier answers when a value is
     * decoded or encoded (not when the codec is built: mods build theirs in static initializers, before any tags are loaded).
     */
    static <T> com.mojang.serialization.Codec<Tag1171<T>> codec(java.util.function.Supplier<TagCollection1171<T>> tags) {
        return Identifier.CODEC.flatXmap(
                id -> {
                    Tag1171<T> tag = tags.get().getTag(id);
                    return tag != null ? com.mojang.serialization.DataResult.success(tag) : com.mojang.serialization.DataResult.error(() -> "Unknown tag: " + id);
                },
                tag -> {
                    Identifier id = tags.get().getId(tag);
                    return id != null ? com.mojang.serialization.DataResult.success(id) : com.mojang.serialization.DataResult.error(() -> "Unknown tag");
                });
    }

    /** 1.17's {@code Tag.Named} (and Forge 37's {@code Tags.IOptionalNamedTag}): a tag with its name. */
    interface Named<T> extends Tag1171<T> {
        Identifier getName();

        /** Forge 36's {@code Tags.IOptionalNamedTag.isDefaulted()}: no data pack defined the tag, so it holds only its defaults. */
        default boolean isDefaulted() {
            return false;
        }
    }
}
