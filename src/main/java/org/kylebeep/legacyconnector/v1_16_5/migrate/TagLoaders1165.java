package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagLoader;
import org.kylebeep.legacyconnector.v1_17_1.migrate.SetTag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182;

/**
 * 1.16's {@code TagLoader} used as a mod's own tag loader (tags of a registry of its own, in its own data folder): built with a lookup, a folder and
 * a type name (the name only named the type in log lines; 1.17 dropped it, the loader row drops it), it read the builders on a worker thread
 * ({@code prepare(resourceManager, executor)}) and built the collection from them ({@code load(builders)}). 1.21.1's loader does both with
 * {@code load(resourceManager)} and {@code build(builders)}; a builder is the stage's {@link TagBuilder1182} (the list of a tag's entries).
 */
public final class TagLoaders1165 {
    private TagLoaders1165() {}

    public static <T> CompletableFuture<Map<Identifier, TagBuilder1182>> prepare(TagLoader<T> loader, ResourceManager resources, Executor executor) {
        return CompletableFuture.supplyAsync(() -> {
            Map<Identifier, TagBuilder1182> out = new LinkedHashMap<>();
            loader.load(resources).forEach((id, entries) -> out.put(id, builder(entries)));
            return out;
        }, executor);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> TagCollection1171<T> load(TagLoader<T> loader, Map builders) {
        Map<Identifier, Collection<T>> built = loader.build((Map) builders);
        Map<Identifier, Tag1171<T>> tags = new LinkedHashMap<>();
        built.forEach((id, values) -> tags.put(id, SetTag1171.create(new LinkedHashSet<>(values))));
        return TagCollection1171.of(tags);
    }

    private static TagBuilder1182 builder(List<TagLoader.EntryWithSource> entries) {
        if (entries instanceof TagBuilder1182 b) return b;
        TagBuilder1182 b = new TagBuilder1182();
        b.addAll(entries);
        return b;
    }
}
