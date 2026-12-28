package org.kylebeep.legacyconnector.v1_19_2.client.model;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.client.renderer.texture.atlas.SpriteSources;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.v1_19_2.migrate.PackResources1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.UnlistedListing1192;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Block-atlas textures of a 1.18.2/1.19.2 pack that answers by id but does not list them ({@link UnlistedAssets1192} has the blockstates and
 * models). Up to 1.19.2 the atlas held the textures the loaded models referenced; 1.21.1 fills it from its atlas sources, which list texture
 * folders, so such a pack's textures were missing. This source walks, as 1.19.2's model loading did, from the blockstate of each block and the
 * item model of each item in those packs' namespaces through their models and parents (from any pack: a mod jar's model may name a texture
 * only the generated pack has), and adds every texture they name that one of those packs serves, and every texture a model of those packs
 * names (it may be a jar's, in a folder the atlas does not list). Other textures are left to the atlas's own sources.
 */
public final class UnlistedSprites1192 implements SpriteSource {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Models");

    @Override
    public void run(ResourceManager resources, Output output) {
        Set<String> namespaces = new HashSet<>();
        resources.listPacks().forEach(pack -> {
            if (isLegacy(pack)) namespaces.addAll(pack.getNamespaces(PackType.CLIENT_RESOURCES));
        });
        if (namespaces.isEmpty()) return;
        Deque<Identifier> models = new ArrayDeque<>();
        for (Identifier block : BuiltInRegistries.BLOCK.keySet()) {
            if (!namespaces.contains(block.getNamespace())) continue;
            Identifier file = block.withPath(p -> "blockstates/" + p + ".json");
            Optional<Resource> r = resources.getResource(file);
            if (r.isPresent()) UnlistedListing1192.collect(read(r.get()), "model", models);
        }
        for (Identifier item : BuiltInRegistries.ITEM.keySet()) {
            if (namespaces.contains(item.getNamespace())) models.add(item.withPrefix("item/"));
        }
        Set<Identifier> seenModels = new HashSet<>();
        Set<Identifier> seenTextures = new HashSet<>();
        int added = 0;
        while (!models.isEmpty()) {
            Identifier model = models.poll();
            if (!seenModels.add(model)) continue;
            Optional<Resource> r = resources.getResource(model.withPath(p -> "models/" + p + ".json"));
            if (r.isEmpty()) continue;
            boolean unlistedModel = UnlistedAssets1192.isLegacy(r.get());
            JsonElement json = read(r.get());
            if (json == null) continue;
            UnlistedListing1192.collect(json, "parent", models);
            // item overrides and loader parts name further models
            UnlistedListing1192.collect(json, "model", models);
            Deque<Identifier> textures = new ArrayDeque<>();
            strings(json, textures);
            for (Identifier texture : textures) {
                if (seenTextures.contains(texture)) continue;
                Optional<Resource> png = resources.getResource(TEXTURE_ID_CONVERTER.idToFile(texture));
                // a generated model may name a jar's texture outside the folders the atlas lists (1.19.2 stitched what models named)
                if (png.isPresent() && (unlistedModel || UnlistedAssets1192.isLegacy(png.get()))) {
                    seenTextures.add(texture);
                    output.add(texture, png.get());
                    added++;
                }
            }
        }
        if (added > 0) LOG.info("{} block-atlas texture(s) of unlisted 1.18.2/1.19.2 packs added ({} models read)", added, seenModels.size());
    }

    @Override
    public SpriteSourceType type() {
        return SpriteSources.SINGLE_FILE;
    }

    static boolean isLegacy(PackResources pack) {
        return pack instanceof PackResources1192.Listing || pack instanceof PackResources1192.Listing1182;
    }

    private static JsonElement read(Resource r) {
        try (Reader reader = r.openAsReader()) {
            return JsonParser.parseReader(reader);
        } catch (Exception e) {
            return null;
        }
    }

    /** The values of every {@code textures} object (at any depth: a loader's parts and children have their own) that read as a texture id. */
    private static void strings(JsonElement json, Deque<Identifier> out) {
        if (json == null) return;
        if (json.isJsonArray()) {
            for (JsonElement e : json.getAsJsonArray()) strings(e, out);
        } else if (json instanceof JsonObject o) {
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                if (e.getKey().equals("textures") && e.getValue() instanceof JsonObject textures) {
                    for (JsonElement t : textures.asMap().values()) {
                        if (!t.isJsonPrimitive() || !t.getAsJsonPrimitive().isString()) continue;
                        String v = t.getAsString();
                        // "#name" is a reference; an id is lower case (a stray capitalised string is not one)
                        if (v.isEmpty() || v.startsWith("#") || !v.equals(v.toLowerCase(java.util.Locale.ROOT))) continue;
                        Identifier id = Identifier.tryParse(v);
                        if (id != null) out.add(id);
                    }
                } else if (!e.getKey().equals("elements")) {
                    strings(e.getValue(), out);
                }
            }
        }
    }
}
