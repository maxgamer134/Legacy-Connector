package org.kylebeep.legacyconnector.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;

/** The game's own block tags read from its data files, for code that runs while mods load: no tag is bound then. */
public final class VanillaBlockTags {
    private VanillaBlockTags() {}

    private static final class Files {
        static final Map<ResourceLocation, JsonObject> TAGS = read();
    }

    private static final Map<String, Set<String>> EXPANDED = new ConcurrentHashMap<>();

    /** Whether the game's files put {@code block} into {@code tag} ({@code minecraft:mineable/pickaxe}); false when they cannot be read. */
    public static boolean contains(String tag, ResourceLocation block) {
        return block != null && EXPANDED.computeIfAbsent(tag, t -> expand(t, Files.TAGS)).contains(block.toString());
    }

    private static Map<ResourceLocation, JsonObject> read() {
        try {
            return ModernSmelting.tagFiles(net.minecraft.server.packs.repository.ServerPacksSource.createVanillaPackSource(), "tags/block");
        } catch (RuntimeException | LinkageError e) {
            return Map.of();
        }
    }

    /** The ids of a tag, those of the tags it names included. */
    static Set<String> expand(String tag, Map<ResourceLocation, JsonObject> tags) {
        Set<String> out = new LinkedHashSet<>();
        expand(ResourceLocation.tryParse(tag), tags, out, new LinkedHashSet<>());
        return Set.copyOf(out);
    }

    private static void expand(ResourceLocation tag, Map<ResourceLocation, JsonObject> tags, Set<String> into, Set<ResourceLocation> visiting) {
        JsonObject json = tag == null ? null : tags.get(tag);
        if (json == null || !visiting.add(tag) || !json.has("values") || !json.get("values").isJsonArray()) return;
        for (JsonElement v : json.getAsJsonArray("values")) {
            String id = v.isJsonPrimitive() ? v.getAsString() : v.isJsonObject() ? ModernSmelting.string(v.getAsJsonObject(), "id") : null;
            if (id == null) continue;
            if (id.startsWith("#")) {
                expand(ResourceLocation.tryParse(id.substring(1)), tags, into, visiting);
            } else {
                ResourceLocation block = ResourceLocation.tryParse(id);
                if (block != null) into.add(block.toString());
            }
        }
    }
}
