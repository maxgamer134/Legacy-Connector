package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.google.common.collect.ImmutableSet;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagLoader;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge 1.18.2's {@code Tag.Builder} (forward stage B, a hand row of {@code mc-classes.tsv}). In 1.18.2 one class held a tag's entries with their
 * source pack: {@code TagLoader.load} returned {@code Map<ResourceLocation, Tag.Builder>}, and mods (KubeJS, Tinkers' Construct, ...) read and change
 * those builders in place. 1.19 split it: the loader keeps {@code List<TagLoader.EntryWithSource>} per tag (1.18.2's {@code Tag.BuilderEntry} is
 * {@code EntryWithSource}), and {@code TagBuilder} became the data-generation builder without sources.
 *
 * <p>So the 1.18.2 builder is the loader's list: this class IS a {@code List<EntryWithSource>}, and while the 1.18.2 to 1.20.1 hosting is on, 1.21.1's
 * {@code TagLoader.load} creates its per-tag lists as instances of it ({@code TagLoaderLegacyBuilderMixin}). Vanilla sees an ordinary list; a 1.18.2
 * mod sees its builder; a builder a mod creates and puts into the map is a list vanilla reads. The 1.18.2 field {@code entries} (accessor mixins read it)
 * is the list itself.
 *
 * <p>Differences: NeoForge keeps a tag file's {@code remove} entries in the same list (flag {@code remove}), where Forge 1.18.2 kept them apart;
 * {@link #getEntries()} and {@link #getRemoveEntries()} split them as 1.18.2 did, a mod that walks {@link #entries} also sees the removals. The data
 * generation role ({@code TagsProvider} handing out 1.18.2 builders) is not covered: those calls stay unresolved, which matters only to a data run.
 */
public class TagBuilder1182 extends ArrayList<TagLoader.EntryWithSource> {
    /** 1.18.2's {@code Tag.Builder.entries}: the entries of this builder, which is the list itself. */
    public final List<TagLoader.EntryWithSource> entries = this;
    /** Forge 1.18.2's {@code replace} flag of a built tag file (written by {@link #serializeToJson()}). */
    private boolean replace;
    /** The source name of entries read without one (it only appears in messages). */
    private static final String SOURCE = "legacyconnector";

    private static volatile Boolean enabled;

    public TagBuilder1182() {
    }

    /** 1.18.2's {@code Tag.Builder.tag()}. */
    public static TagBuilder1182 tag() {
        return new TagBuilder1182();
    }

    /**
     * The factory {@code TagLoader.load} uses for a tag's entry list: this class while the 1.18.2-1.20.1 hosting is on (config
     * {@code experimental.forge1201}, the same on server and client), the original factory otherwise.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Function listFactory(Function original) {
        return hosting() ? (Function) key -> new TagBuilder1182() : original;
    }

    /** An empty entry list of the kind {@code TagLoader.load} makes: whatever the layer puts into the loader's map must be one of these. */
    public static List<TagLoader.EntryWithSource> newList() {
        return hosting() ? new TagBuilder1182() : new ArrayList<>();
    }

    public static boolean hosting() {
        Boolean on = enabled;
        if (on == null) {
            String v = org.kylebeep.legacyconnector.core.LegacyConfig.currentValue("experimental.forge1201", "true");
            enabled = on = !"false".equalsIgnoreCase(v == null ? "" : v.trim());
        }
        return on;
    }

    /** 1.18.2's {@code add(Tag.Entry, String)}. */
    public TagBuilder1182 add(TagEntry entry, String source) {
        super.add(new TagLoader.EntryWithSource(entry, source));
        return this;
    }

    public TagBuilder1182 addElement(ResourceLocation id, String source) {
        return add(TagEntry.element(id), source);
    }

    public TagBuilder1182 addOptionalElement(ResourceLocation id, String source) {
        return add(TagEntry.optionalElement(id), source);
    }

    public TagBuilder1182 addTag(ResourceLocation id, String source) {
        return add(TagEntry.tag(id), source);
    }

    public TagBuilder1182 addOptionalTag(ResourceLocation id, String source) {
        return add(TagEntry.optionalTag(id), source);
    }

    /** Forge 1.18.2: an entry the tag file removes. */
    public TagBuilder1182 removeElement(ResourceLocation id, String source) {
        super.add(new TagLoader.EntryWithSource(TagEntry.element(id), source, true));
        return this;
    }

    /** Forge 1.18.2: a tag the tag file removes. */
    public TagBuilder1182 removeTag(ResourceLocation id, String source) {
        super.add(new TagLoader.EntryWithSource(TagEntry.tag(id), source, true));
        return this;
    }

    public TagBuilder1182 replace() {
        return replace(true);
    }

    public TagBuilder1182 replace(boolean value) {
        this.replace = value;
        return this;
    }

    /** 1.18.2's {@code getEntries()}: the entries the tag adds (Forge kept the removals apart). */
    public Stream<TagLoader.EntryWithSource> getEntries() {
        return stream().filter(e -> !e.remove());
    }

    /** Forge 1.18.2's {@code getRemoveEntries()}. */
    public Stream<TagLoader.EntryWithSource> getRemoveEntries() {
        return stream().filter(TagLoader.EntryWithSource::remove);
    }

    /**
     * {@code addFromJson(JsonObject, String)} of 1.16 to 1.18.2: a tag file's values, each on its own ({@link #parseEntry}), and Forge's {@code remove}
     * list; {@code replace} clears the entries first. Mods inject here to take entry kinds of their own out of the file.
     */
    public TagBuilder1182 addFromJson(JsonObject json, String source) {
        return read(json, source, TagBuilder1182::parseEntry);
    }

    /**
     * {@code addFromJson(elementLookup, json)} of 1.14 and 1.15, where entries had no source yet; the place for those versions' hooks. An element the
     * registry does not have is reported when the tag is built.
     */
    @SuppressWarnings("rawtypes")
    public TagBuilder1182 addFromJson(Function elements, JsonObject json) {
        return addFromJson(json, SOURCE);
    }

    private TagBuilder1182 read(JsonObject json, String source, Function<JsonElement, TagEntry> parser) {
        deserializeTagAdditions(new java.util.ArrayList<>(), json, new java.util.ArrayList<>());
        List<TagEntry> values = entries(json, "values", parser), removals = entries(json, "remove", parser);
        if (json.has("replace") && json.get("replace").getAsBoolean()) {
            clear();
            replace = true;
        }
        for (TagEntry e : values) super.add(new TagLoader.EntryWithSource(e, source));
        for (TagEntry e : removals) super.add(new TagLoader.EntryWithSource(e, source, true));
        return this;
    }

    /**
     * 1.18.2's {@code Tag.Builder.parseEntry(JsonElement)} (private there): one value of a tag file as an entry, the way 1.21.1 reads it, an error for
     * anything else. Mods that add entry kinds of their own ({@link LegacyTagEntry1182}) inject at its head and return their entry for their
     * {@code "type"}; {@link #parseTagFile} reads a tag file 1.21.1 could not read through it.
     */
    public static TagEntry parseEntry(JsonElement json) {
        return TagEntry.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(JsonSyntaxException::new);
    }

    /**
     * Forge 1.18.2's {@code ForgeHooks.deserializeTagAdditions(entries, json, all)}, which read a tag file's {@code remove} list: a place for its hooks, which
     * take entries of kinds a mod adds out of the list. {@link #parseTagFile} reads the list itself, from the copy the hooks changed.
     */
    public static void deserializeTagAdditions(java.util.List<?> entries, JsonObject json, java.util.List<?> all) {
    }

    /**
     * A tag file the way {@code Tag.Builder.addFromJson} of 1.14 to 1.18.2 read it: each value on its own ({@link #parseEntry}, where mods add their own
     * entry kinds), NeoForge's {@code remove} list likewise. {@code TagLoader.load} asks this when 1.21.1's {@code TagFile.CODEC} cannot read a file
     * (TagLoaderLegacyBuilderMixin); the vanilla error stands when this fails too. {@code elements} answers the thing with an id, for the hooks.
     */
    @SuppressWarnings("rawtypes")
    public static DataResult<TagFile> parseTagFile(JsonElement json, Function elements) {
        return file(json, (builder, obj) -> builder.addFromJson(elements, obj));
    }

    static DataResult<TagFile> parseTagFileWith(JsonElement json, Function<JsonElement, TagEntry> entries) {
        return file(json, (builder, obj) -> builder.read(obj, SOURCE, entries));
    }

    private static DataResult<TagFile> file(JsonElement json, java.util.function.BiConsumer<TagBuilder1182, JsonObject> reader) {
        try {
            if (!json.isJsonObject()) return DataResult.error(() -> "Not a tag file: " + json);
            TagBuilder1182 builder = new TagBuilder1182();
            reader.accept(builder, json.getAsJsonObject().deepCopy());
            return DataResult.success(new TagFile(builder.getEntries().map(TagLoader.EntryWithSource::entry).toList(), builder.replace,
                    builder.getRemoveEntries().map(TagLoader.EntryWithSource::entry).toList()));
        } catch (RuntimeException e) {
            return DataResult.error(() -> "Not a legacy tag file either: " + e.getMessage());
        }
    }

    private static List<TagEntry> entries(JsonObject obj, String key, Function<JsonElement, TagEntry> parser) {
        List<TagEntry> out = new ArrayList<>();
        if (!obj.has(key)) {
            if (key.equals("values")) throw new JsonSyntaxException("Missing values");
            return out;
        }
        JsonArray array = obj.getAsJsonArray(key);
        for (JsonElement e : array) out.add(java.util.Objects.requireNonNull(parser.apply(e), "entry"));
        return out;
    }

    /**
     * 1.18.2's {@code build(tags, elements)}: the tag, or the entries whose element or tag is missing. Its two collections and the one question whether
     * anything is missing stand as 1.18.2 had them: mods take those entries out there, and read the finished tag at the end.
     */
    public <T> Either<Collection<TagLoader.EntryWithSource>, Tag1171<T>> build(Function<ResourceLocation, Tag1171<T>> tags, Function<ResourceLocation, T> elements) {
        ImmutableSet.Builder<T> values = ImmutableSet.builder();
        List<TagLoader.EntryWithSource> missing = new ArrayList<>();
        resolve(TagEntries1182.lookup(tags, elements), values, missing);
        return missing.isEmpty() ? Either.right(BuiltTag1182.copyOf(values.build())) : Either.left(missing);
    }

    /** The entries in their order, a removal taking out what came before it, as the game's loader does it. */
    private <T> void resolve(TagEntry.Lookup<T> lookup, ImmutableSet.Builder<T> values, List<TagLoader.EntryWithSource> missing) {
        Set<T> found = new LinkedHashSet<>();
        for (TagLoader.EntryWithSource e : this) {
            if (!e.entry().build(lookup, e.remove() ? found::remove : found::add)) missing.add(e);
        }
        values.addAll(found);
    }

    /** Whether a mod's mixin is in this class's {@code build}, which 1.21.1's loader does not call by itself. */
    private static final class Hooked {
        static final boolean BUILD = in(TagBuilder1182.class);

        static boolean in(Class<?> type) {
            for (java.lang.reflect.Method m : type.getDeclaredMethods()) {
                if (!m.isAnnotationPresent(org.spongepowered.asm.mixin.transformer.meta.MixinMerged.class)) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length > 2 && p[0] == Function.class && p[1] == Function.class && p[2] == CallbackInfoReturnable.class) return true;
            }
            return false;
        }
    }

    /**
     * The tag 1.21.1's loader is about to build, through {@link #build} when a mod has a hook there; null when none has, or when something is still missing
     * after the hooks: then the game builds it and says what.
     */
    public static <T> Collection<T> buildHooked(TagEntry.Lookup<T> lookup, List<TagLoader.EntryWithSource> entries) {
        return entries instanceof TagBuilder1182 builder && Hooked.BUILD ? builder.buildFor(lookup) : null;
    }

    <T> Collection<T> buildFor(TagEntry.Lookup<T> lookup) {
        Function<ResourceLocation, Tag1171<T>> tags = id -> {
            Collection<T> tag = lookup.tag(id);
            return tag == null ? null : BuiltTag1182.of(tag);
        };
        return build(tags, lookup::element).right().map(tag -> tag instanceof BuiltTag1182<T> built ? built : BuiltTag1182.copyOf(tag.getValues())).orElse(null);
    }

    /** 1.18.2's {@code serializeToJson()}: the tag file of this builder ({@code replace} always written, as 1.18.2 did). */
    public JsonObject serializeToJson() {
        List<TagEntry> values = new ArrayList<>();
        List<TagEntry> removals = new ArrayList<>();
        for (TagLoader.EntryWithSource e : this) (e.remove() ? removals : values).add(e.entry());
        JsonElement json = TagFile.CODEC.encodeStart(JsonOps.INSTANCE, new TagFile(values, replace, removals)).getOrThrow();
        JsonObject out = json.isJsonObject() ? json.getAsJsonObject() : new JsonObject();
        if (!out.has("replace")) out.addProperty("replace", replace);
        return out;
    }
}
