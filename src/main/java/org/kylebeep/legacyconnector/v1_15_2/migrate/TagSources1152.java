package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagEntries1182;

/**
 * 1.14 and 1.15's {@code Tag.getSource()}: the entries a tag was built from, a {@code Tag.TagEntry} for each tag named in its files and a
 * {@code Tag.ValuesEntry} of one value for each block, item ... (mods walk them to find the innermost tag of an ore). 1.21.1 forgets them once the tags are
 * built, so the loader's lists are kept while mods of those versions are loaded. The client of another machine's server got only the values then: one
 * {@code ValuesEntry} of all.
 */
public final class TagSources1152 {
    /** The entries of the last load by the loader's directory ({@code tags/item}), then by tag. */
    private static final Map<String, Map<ResourceLocation, List<TagLoader.EntryWithSource>>> LOADED = new ConcurrentHashMap<>();
    private static final Map<TagKey<?>, List<TagEntry>> READ = new ConcurrentHashMap<>();

    static {
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent event) -> {
            // tags sent by a server on another machine: what this one loaded before is not theirs
            if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED && event.shouldUpdateStaticData()) LOADED.clear();
            READ.clear();
        });
    }

    private TagSources1152() {}

    /** The tag loader built these. */
    public static void loaded(String directory, Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags) {
        LOADED.put(directory, Map.copyOf(tags));
        READ.clear();
    }

    /** {@code tag.getSource()} of any tag. */
    public static Collection<?> of(Tag1171<?> tag) {
        if (tag instanceof LegacyTag1152<?> own) return own.getSource();
        if (tag instanceof LegacyTagWrapper1152<?> wrapper) return wrapper.getSource();
        if (!(tag instanceof NamedTag1171<?> named)) return values(tag);
        if (named.isDefaulted()) return List.of(); // no such tag: 1.15's empty one
        return READ.computeIfAbsent(named.key(), key -> read(key, tag));
    }

    static List<TagEntry> read(TagKey<?> key, Tag1171<?> tag) {
        Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags = LOADED.get(Registries.tagsDirPath(key.registry()));
        List<TagLoader.EntryWithSource> entries = tags == null ? null : tags.get(key.location());
        if (entries == null) return values(tag);
        Registry<?> registry = BuiltInRegistries.REGISTRY.get(key.registry().location());
        // a set keeps a tag or value named by several files once, and lets a "remove" entry (NeoForge) take it out again
        LinkedHashSet<Named> names = new LinkedHashSet<>();
        for (TagLoader.EntryWithSource e : entries) {
            Named name = new Named(e.entry().getId(), e.entry().isTag());
            if (e.remove()) names.remove(name); else names.add(name);
        }
        List<TagEntry> out = new ArrayList<>(names.size());
        for (Named name : names) {
            if (name.tag) out.add(new TagEntries1182.TagRefEntry(name.id));
            else if (registry != null && org.kylebeep.legacyconnector.core.host.HostRegistries.has(registry, name.id)) out.add(new LegacyTagValues1152(java.util.Collections.singleton(registry.get(name.id))));
        }
        return List.copyOf(out);
    }

    private record Named(ResourceLocation id, boolean tag) {}

    private static List<TagEntry> values(Tag1171<?> tag) {
        return tag.getValues().isEmpty() ? List.of() : List.of(new LegacyTagValues1152(new ArrayList<>(tag.getValues())));
    }
}
