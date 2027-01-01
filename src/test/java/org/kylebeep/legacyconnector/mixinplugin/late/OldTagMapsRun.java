package org.kylebeep.legacyconnector.mixinplugin.late;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182;

/** The game's tag loader builds tags of strings; prints what comes out of it. */
public final class OldTagMapsRun {
    private OldTagMapsRun() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("test", path);
    }

    private static void add(Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags, String tag, TagEntry... entries) {
        List<TagLoader.EntryWithSource> list = TagBuilder1182.newList();
        for (TagEntry e : entries) list.add(new TagLoader.EntryWithSource(e, "pack"));
        tags.put(id(tag), list);
    }

    public static void main(String[] args) {
        Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags = new LinkedHashMap<>();
        add(tags, "plain", TagEntry.element(id("b")), TagEntry.element(id("a")), TagEntry.element(id("b")));
        add(tags, "above", TagEntry.element(id("c")), TagEntry.tag(id("plain")));
        add(tags, "replaced", TagEntry.element(id("a")));
        add(tags, "holed", TagEntry.element(id("a")), TagEntry.element(id("nothing")));
        add(tags, "less", TagEntry.element(id("a")), TagEntry.element(id("b")));
        tags.get(id("less")).add(new TagLoader.EntryWithSource(TagEntry.element(id("a")), "pack", true));
        try {
            TagLoader<String> loader = new TagLoader<>(name -> name.getPath().equals("nothing") ? Optional.empty() : Optional.of(name.getPath()), "tags/test");
            Map<ResourceLocation, Collection<String>> built = loader.build(tags);
            for (String tag : List.of("plain", "above", "replaced", "holed", "less")) {
                Collection<String> values = built.get(id(tag));
                System.out.println("TAG game " + tag + " " + (values == null ? "none" : List.copyOf(values)));
            }
        } catch (ClassCastException e) {
            System.out.println("TAG threw " + e.getMessage().replaceAll(" \\(.*", ""));
        }
        System.out.flush();
        System.exit(0);
    }
}
