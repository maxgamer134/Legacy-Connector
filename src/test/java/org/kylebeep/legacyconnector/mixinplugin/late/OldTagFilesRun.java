package org.kylebeep.legacyconnector.mixinplugin.late;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagLoader;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182;

/** The game's tag loader builds item tags from the game's own files; prints what each file names and what a hook kept under the finished tag. */
public final class OldTagFilesRun {
    private OldTagFilesRun() {}

    private static final Map<ResourceLocation, List<TagLoader.EntryWithSource>> TAGS = new LinkedHashMap<>();

    private static void file(String name) throws Exception {
        ResourceLocation id = ResourceLocation.withDefaultNamespace(name);
        if (TAGS.containsKey(id)) return;
        // mods on the class path add to the game's tags with files of the same name: the game's own one names only its own things
        for (URL url : Collections.list(OldTagFilesRun.class.getClassLoader().getResources("data/minecraft/tags/item/" + name + ".json"))) {
            try (InputStream in = url.openStream()) {
                JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                boolean own = true;
                for (JsonElement v : json.getAsJsonArray("values")) own &= v.isJsonPrimitive() && v.getAsString().matches("#?minecraft:.*");
                if (own) {
                    read(id, json);
                    return;
                }
            }
        }
        throw new IllegalStateException("the game has no item tag " + name);
    }

    private static void read(ResourceLocation id, JsonObject json) throws Exception {
        List<TagLoader.EntryWithSource> list = TagBuilder1182.newList();
        TAGS.put(id, list);
        for (TagEntry e : TagFile.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().entries()) list.add(new TagLoader.EntryWithSource(e, "vanilla"));
        List<String> elements = new ArrayList<>(), tags = new ArrayList<>();
        JsonArray values = json.getAsJsonArray("values");
        for (JsonElement v : values) {
            String s = v.isJsonObject() ? v.getAsJsonObject().get("id").getAsString() : v.getAsString();
            if (s.startsWith("#")) tags.add(s.substring(1));
            else elements.add(s);
        }
        System.out.println("TAG file " + id.getPath() + " " + elements + " " + tags);
        for (String tag : tags) file(ResourceLocation.parse(tag).getPath());
    }

    public static void main(String[] args) throws Exception {
        file("planks");
        file("logs");
        read(ResourceLocation.withDefaultNamespace("own"), JsonParser.parseString("{\"values\":[\"minecraft:stone\",\"#minecraft:planks\","
                + "{\"id\":\"minecraft:dirt\",\"required\":false},{\"id\":\"#minecraft:logs\",\"required\":false}]}").getAsJsonObject());
        Map<ResourceLocation, Collection<String>> built = new TagLoader<String>(name -> Optional.of(name.getPath()), "tags/item").build(TAGS);
        Map<?, ?> raw = (Map<?, ?>) System.getProperties().get("tag.raw");
        built.forEach((id, tag) -> System.out.println("TAG read " + id.getPath() + " " + (raw == null ? null : raw.get(tag))));
        System.out.flush();
        System.exit(0);
    }
}
