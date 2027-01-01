package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import org.kylebeep.legacyconnector.v1_17_1.migrate.SetTag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;

/**
 * 1.16-1.18's built-in tag entry kinds, {@code Tag.ElementEntry}, {@code Tag.OptionalElementEntry}, {@code Tag.TagEntry} and {@code Tag.OptionalTagEntry}
 * (SRG {@code ITag$ItemEntry}, ...), one class each with a public {@code id}. 1.19 folded them into the class {@code TagEntry} (an id and two flags).
 * Each stand-in is a 1.21.1 {@code TagEntry} of its kind (so the tag loader and builders take it) that keeps 1.18's public {@code id} field and type,
 * so a mod's {@code new}, {@code instanceof} and field reads keep working on the entries it made. Entries the game's loader made are plain
 * {@code TagEntry}s, not instances of these classes (1.21.1 builds them from the tag file itself).
 * {@link #serializeTo} is 1.18's {@code Tag.Entry.serializeTo(JsonArray)} on any entry: its tag-file form, as 1.18 wrote it.
 *
 * <p>The builder calls of 1.16-1.18's {@code Tag.Builder} that {@link TagBuilder1182} (a list of the loader's entries) cannot declare itself:
 * {@link #add} (1.18's {@code add(BuilderEntry)} answered the builder, a list's {@code add} answers a boolean), {@link #build} and
 * {@link #getUnresolvedEntries} (resolve the entries against the caller's tag and element lookups, through 1.21.1's {@code TagEntry.build}).
 */
public final class TagEntries1182 {
    private TagEntries1182() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean element(ResourceLocation id, Function elements, java.util.function.Consumer out) {
        Object found = elements.apply(id);
        if (found != null) out.accept(found);
        return found != null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean tag(ResourceLocation id, Function tags, java.util.function.Consumer out) {
        Object found = tags.apply(id);
        if (found != null) ((org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171<?>) found).getValues().forEach(out);
        return found != null;
    }

    public static class ElementEntry extends TagEntry {
        public final ResourceLocation id;

        public ElementEntry(ResourceLocation id) {
            super(id, false, true);
            this.id = id;
        }

        /** 1.16 and 1.17's {@code build(tags, elements, out)}: whether what it names is there or need not be. */
        @SuppressWarnings("rawtypes")
        public boolean build(Function tags, Function elements, java.util.function.Consumer out) {
            return TagEntries1182.element(id, elements, out);
        }
    }

    public static class OptionalElementEntry extends TagEntry {
        public final ResourceLocation id;

        public OptionalElementEntry(ResourceLocation id) {
            super(id, false, false);
            this.id = id;
        }

        /** 1.16 and 1.17's {@code build(tags, elements, out)}: whether what it names is there or need not be. */
        @SuppressWarnings("rawtypes")
        public boolean build(Function tags, Function elements, java.util.function.Consumer out) {
            TagEntries1182.element(id, elements, out);
            return true;
        }
    }

    public static class TagRefEntry extends TagEntry {
        public final ResourceLocation id;

        public TagRefEntry(ResourceLocation id) {
            super(id, true, true);
            this.id = id;
        }

        /** 1.16 and 1.17's {@code build(tags, elements, out)}: whether what it names is there or need not be. */
        @SuppressWarnings("rawtypes")
        public boolean build(Function tags, Function elements, java.util.function.Consumer out) {
            return TagEntries1182.tag(id, tags, out);
        }

        private Object tag;

        /** 1.14 and 1.15's {@code canBuild(tagLookup)}: whether the tag is there; the first one found is kept, the lookup is not asked again. */
        @SuppressWarnings({"unchecked", "rawtypes"})
        public boolean canBuild(Function tags) {
            if (tag == null) tag = tags.apply(id);
            return tag != null;
        }
    }

    public static class OptionalTagEntry extends TagEntry {
        public final ResourceLocation id;

        public OptionalTagEntry(ResourceLocation id) {
            super(id, true, false);
            this.id = id;
        }

        /** 1.16 and 1.17's {@code build(tags, elements, out)}: whether what it names is there or need not be. */
        @SuppressWarnings("rawtypes")
        public boolean build(Function tags, Function elements, java.util.function.Consumer out) {
            TagEntries1182.tag(id, tags, out);
            return true;
        }
    }

    /** {@code entry.serializeTo(array)}: a mod's own entry kind writes itself; a built-in kind is written as its tag-file form (TagEntry.CODEC). */
    public static void serializeTo(TagEntry entry, JsonArray array) {
        if (entry instanceof LegacyTagEntry1182 legacy) {
            legacy.serializeTo(array);
            return;
        }
        JsonElement json = TagEntry.CODEC.encodeStart(JsonOps.INSTANCE, entry).getOrThrow();
        array.add(json);
    }

    /** {@code builder.add(entryWithSource)}: the entry appended, the builder answered. */
    public static TagBuilder1182 add(TagBuilder1182 builder, TagLoader.EntryWithSource entry) {
        builder.add(entry);
        return builder;
    }

    /**
     * 1.16.5-1.18.2's {@code new TagAppender(builder, registry, source)} (a furniture mod makes one through a constructor invoker for the tags it generates at
     * startup): 1.21.1's appender writes to its own {@code TagBuilder}, this one's entries go into the mod's builder under the source given.
     */
    public static <T> net.minecraft.data.tags.TagsProvider.TagAppender<T> appender(TagBuilder1182 builder, net.minecraft.core.Registry<T> registry, String source) {
        return new BuilderAppender<>(new net.minecraft.tags.TagBuilder() {
            @Override
            public net.minecraft.tags.TagBuilder add(TagEntry entry) {
                builder.add(entry, source);
                return this;
            }
        }, source);
    }

    /** 1.19-1.19.2's {@code new TagAppender(builder, registry, source)}: the builder is the game's own already, only the registry went. */
    public static <T> net.minecraft.data.tags.TagsProvider.TagAppender<T> appender(net.minecraft.tags.TagBuilder builder, net.minecraft.core.Registry<T> registry, String source) {
        return new BuilderAppender<>(builder, source);
    }

    private static final class BuilderAppender<T> extends net.minecraft.data.tags.TagsProvider.TagAppender<T> {
        BuilderAppender(net.minecraft.tags.TagBuilder builder, String source) {
            super(builder, source);
        }
    }

    private static <T> TagEntry.Lookup<T> lookup(Function<ResourceLocation, Tag1171<T>> tags, Function<ResourceLocation, T> elements) {
        return new TagEntry.Lookup<>() {
            @Override
            public T element(ResourceLocation id) {
                return elements.apply(id);
            }

            @Override
            public Collection<T> tag(ResourceLocation id) {
                Tag1171<T> tag = tags.apply(id);
                return tag == null ? null : tag.getValues();
            }
        };
    }

    /**
     * {@code builder.build(tags, elements)}: the tag of the builder's entries (the removal entries of a NeoForge tag file taken out), or empty when a
     * required element or tag is missing, as 1.16-1.18 answered.
     */
    public static <T> Optional<Tag1171<T>> build(TagBuilder1182 builder, Function<ResourceLocation, Tag1171<T>> tags, Function<ResourceLocation, T> elements) {
        TagEntry.Lookup<T> lookup = lookup(tags, elements);
        Set<T> values = new LinkedHashSet<>();
        for (TagLoader.EntryWithSource e : builder) {
            if (e.remove()) continue;
            if (!e.entry().build(lookup, values::add)) return Optional.empty();
        }
        for (TagLoader.EntryWithSource e : builder) {
            if (e.remove()) e.entry().build(lookup, values::remove);
        }
        return Optional.of(SetTag1171.create(values));
    }

    /** {@code builder.getUnresolvedEntries(tags, elements)}: the entries whose required element or tag the lookups do not have. */
    public static <T> Stream<TagLoader.EntryWithSource> getUnresolvedEntries(TagBuilder1182 builder, Function<ResourceLocation, Tag1171<T>> tags,
            Function<ResourceLocation, T> elements) {
        return builder.stream().filter(e -> !e.remove() && !e.entry().verifyIfPresent(id -> elements.apply(id) != null, id -> tags.apply(id) != null));
    }
}
