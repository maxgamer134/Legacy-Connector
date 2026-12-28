package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.google.gson.JsonArray;
import java.util.AbstractSet;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagEntries1182;

/**
 * 1.14 and 1.15's {@code Tag.Builder} and {@code Tag.Entry} calls on the later stages' {@link TagBuilder1182}: entries had no source pack yet, and a builder
 * took the blocks and items themselves ({@link LegacyTagValues1152}).
 */
public final class Tags1152 {
    /** The source name of an entry 1.15 code added (1.16 introduced the names; they only appear in messages). */
    private static final String SOURCE = "legacyconnector";

    private Tags1152() {}

    /** {@code entry.serializeTo(array, idOf)} on any entry. */
    @SuppressWarnings("rawtypes")
    public static void serializeTo(TagEntry entry, JsonArray array, Function idOf) {
        if (entry instanceof LegacyTagEntry1152 own) own.serializeTo(array, idOf);
        else TagEntries1182.serializeTo(entry, array);
    }

    /** The private set {@code Tag.Builder.values}: the builder's entries, changes go to the builder. */
    public static Set<TagEntry> values(TagBuilder1182 builder) {
        return new AbstractSet<>() {
            @Override
            public Iterator<TagEntry> iterator() {
                Iterator<TagLoader.EntryWithSource> it = builder.iterator();
                return new Iterator<>() {
                    @Override
                    public boolean hasNext() {
                        return it.hasNext();
                    }

                    @Override
                    public TagEntry next() {
                        return it.next().entry();
                    }

                    @Override
                    public void remove() {
                        it.remove();
                    }
                };
            }

            @Override
            public int size() {
                return builder.size();
            }

            @Override
            public boolean add(TagEntry entry) {
                if (contains(entry)) return false;
                builder.add(entry, SOURCE);
                return true;
            }
        };
    }

    public static TagBuilder1182 add(TagBuilder1182 builder, TagEntry entry) {
        return builder.add(entry, SOURCE);
    }

    public static TagBuilder1182 addValue(TagBuilder1182 builder, Object value) {
        return builder.add(new LegacyTagValues1152(List.of(value)), SOURCE);
    }

    public static TagBuilder1182 addValues(TagBuilder1182 builder, Object[] values) {
        return builder.add(new LegacyTagValues1152(List.of(values)), SOURCE);
    }

    public static TagBuilder1182 addAll(TagBuilder1182 builder, Collection<?> values) {
        return builder.add(new LegacyTagValues1152(values), SOURCE);
    }

    public static TagBuilder1182 addTag(TagBuilder1182 builder, Identifier id) {
        return builder.addTag(id, SOURCE);
    }

    public static TagBuilder1182 addTag(TagBuilder1182 builder, Tag1171<?> tag) {
        return builder.addTag(LegacyTagWrapper1152.id(tag), SOURCE);
    }

    /** {@code builder.build(id)}: a named tag of the values given so far; an entry that names another tag needs a collection to read it from. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Tag1171 build(TagBuilder1182 builder, Identifier id) {
        Set<Object> values = new LinkedHashSet<>();
        for (TagLoader.EntryWithSource entry : builder) if (entry.entry() instanceof LegacyTagEntry1152 own) own.build(values);
        return new LegacyTag1152<>(id) {
            private final List<Object> list = List.copyOf(values);

            @Override
            public boolean contains(Object value) {
                return values.contains(value);
            }

            @Override
            public List<Object> getValues() {
                return list;
            }
        };
    }

    /** {@code new TagCollection(idToValue, folder, ordered, name)}: a collection of a registry of the mod's own, not a subclass of it. */
    public static <T> TagCollection1171<T> newCollection(Function<Identifier, Optional<T>> idToValue, String directory, boolean ordered, String name) {
        return new LegacyTagCollection1152<>(idToValue, directory, ordered, name);
    }

    /** {@code keepOrder(boolean)}: entries always keep their order now. */
    public static TagBuilder1182 keepOrder(TagBuilder1182 builder, boolean ordered) {
        return builder;
    }
}
