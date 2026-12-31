package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.v1_12_2.UnitIds1122;

/**
 * Names of 1.12.2 atlas sprites and textures in the modern game. A mod's sprite keeps its name ("mod:blocks/ore": the loader adds the
 * legacy blocks/ and items/ folders to the block atlas); vanilla's moved ("minecraft:blocks/stone" is "minecraft:block/stone").
 * Sprites a mod registers in other folders are added to the block atlas by {@link #contribute}.
 */
public final class Sprites1122 {
    private static final ResourceLocation FORGE_WHITE = ResourceLocation.fromNamespaceAndPath("legacyconnector", "forge_white");
    /** Sprites registered through TextureMap.registerSprite outside the folders the atlas already scans. */
    private static final Set<ResourceLocation> EXTRA = ConcurrentHashMap.newKeySet();
    private static final Map<String, ResourceLocation> NAMES = new ConcurrentHashMap<>();

    private Sprites1122() {}

    /** The modern sprite id of a legacy sprite name ("mod:blocks/x", "minecraft:items/apple", "x" = minecraft:x). */
    public static ResourceLocation modernName(String legacy) {
        if (legacy == null) return ResourceLocation.withDefaultNamespace("missingno");
        return NAMES.computeIfAbsent(legacy, Sprites1122::computeName);
    }

    private static final Map<ResourceLocation, String> LEGACY_NAMES = new ConcurrentHashMap<>();

    /**
     * The name 1.12.2 had for a sprite of the block atlas: {@code minecraft:blocks/planks_oak} for {@code minecraft:block/oak_planks}. Any other
     * sprite, and one whose old name would not lead back to it, keeps its name.
     */
    public static String legacyName(ResourceLocation modern) {
        return LEGACY_NAMES.computeIfAbsent(modern, id -> {
            if (!id.getNamespace().equals("minecraft")) return id.toString();
            String name = "minecraft:" + org.kylebeep.legacyconnector.v1_12_2.VanillaTextures1122.legacy(id.getPath());
            return modernName(name).equals(id) ? name : id.toString();
        });
    }

    private static ResourceLocation computeName(String legacy) {
        int colon = legacy.indexOf(':');
        String ns = UnitIds1122.namespace(UnitIds1122.domainOf(legacy));
        String path = colon < 0 ? legacy : legacy.substring(colon + 1);
        if (path.endsWith(".png")) path = path.substring(0, path.length() - 4);
        if (path.startsWith("textures/")) path = path.substring("textures/".length());
        if (ns.equals("minecraft")) {
            // Forge's ModelLoader.White is a generated opaque-white atlas sprite. OBJ
            // materials also refer to the same white texture as builtin/white.
            if (path.equals("white") || path.equals("builtin/white")) return FORGE_WHITE;
            if (path.equals("missingno")) return ResourceLocation.withDefaultNamespace("missingno");
            // already a modern name (a legacy sprite made for a modern one)
            // In 1.12 paths are relative to textures/. Mods can stitch a font, GUI or any other named folder.
            if (path.contains("/") && !path.startsWith("blocks/") && !path.startsWith("items/")) {
                return ResourceLocation.withDefaultNamespace(Ids.normalizePath(path));
            }
            String modern = org.kylebeep.legacyconnector.v1_7_10.Assets1710.texture(path, !path.startsWith("items/"));
            int c = modern.indexOf(':');
            return ResourceLocation.fromNamespaceAndPath(modern.substring(0, c), modern.substring(c + 1));
        }
        return ResourceLocation.fromNamespaceAndPath(ns, Ids.normalizePath(path));
    }

    /** The block atlas, or null before the client has one. */
    public static TextureAtlas blockAtlas() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.getModelManager() == null) return null;
            return org.kylebeep.legacyconnector.core.client.StitchedAtlases.blocks();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * The block atlas sprites of the bake in progress: models are baked while the reload runs, before the atlas is uploaded (the first load has no
     * atlas to ask, a later one only the previous build's). A legacy model baked then reads its sprites' uvs from here.
     */
    private static volatile java.util.function.Function<ResourceLocation, TextureAtlasSprite> baking;

    public static void setBaking(java.util.function.Function<ResourceLocation, TextureAtlasSprite> getter) {
        baking = getter;
    }

    /** The modern sprite of a legacy name (the missing sprite when the atlas has none of that name), or null with no atlas yet. */
    public static TextureAtlasSprite sprite(String legacy) {
        var getter = baking;
        if (getter != null) {
            try {
                return getter.apply(modernName(legacy));
            } catch (RuntimeException e) {
                return null;
            }
        }
        TextureAtlas atlas = blockAtlas();
        if (atlas == null) return null;
        try {
            return atlas.getSprite(modernName(legacy));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Remembers a sprite a mod registered, so the next atlas build includes it. */
    public static void register(String legacy) {
        ResourceLocation id = modernName(legacy);
        String p = id.getPath();
        if (p.equals("missingno")) return;
        if ((p.startsWith("blocks/") || p.startsWith("items/") || p.startsWith("block/") || p.startsWith("item/")) && !servedAtRunTime(id)) return;
        EXTRA.add(id);
    }

    /** Whether a pack a mod added in code has the sprite's file: such a pack lists nothing, so the atlas does not find the file in its folders. */
    public static boolean servedAtRunTime(ResourceLocation id) {
        try {
            var file = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id.getNamespace(), "textures/" + id.getPath() + ".png");
            var mc = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
            return mc != null && (mc.mcc$runtimeExtraPackExists(file, false) || mc.mcc$runtimeExtraPackExists(file, true));
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** The atlas entry of one sprite: a vanilla texture that has another name today is read from there and keeps the name the model uses. */
    static com.google.gson.JsonObject source(ResourceLocation id) {
        com.google.gson.JsonObject single = new com.google.gson.JsonObject();
        single.addProperty("type", "single");
        single.addProperty("resource", id.toString());
        if (id.getNamespace().equals("minecraft")) {
            var moved = org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations.renamed("textures/" + id.getPath() + ".png");
            if (moved != null) {
                single.addProperty("resource", "minecraft:" + moved.substring("textures/".length(), moved.length() - ".png".length()));
                single.addProperty("sprite", id.toString());
            }
        }
        return single;
    }

    /** Atlas sources for the registered sprites in other folders ({@code single}: the sprite named like its texture file). */
    public static void contribute(Map<String, java.util.function.Supplier<byte[]>> out) {
        String path = "assets/minecraft/atlases/blocks.json";
        var existing = out.get(path);
        com.google.gson.JsonObject atlas = existing == null ? new com.google.gson.JsonObject()
                : com.google.gson.JsonParser.parseString(new String(existing.get(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        com.google.gson.JsonArray sources = atlas.has("sources") ? atlas.getAsJsonArray("sources") : new com.google.gson.JsonArray();
        com.google.gson.JsonObject white = new com.google.gson.JsonObject();
        white.addProperty("type", "single");
        white.addProperty("resource", FORGE_WHITE.toString());
        sources.add(white);
        // Forge made the base of its bucket model from the game's empty bucket under a name of its own; there was no file
        BucketPictures.contribute(out);
        com.google.gson.JsonObject bucket = new com.google.gson.JsonObject();
        bucket.addProperty("type", "single");
        bucket.addProperty("resource", "minecraft:item/bucket");
        bucket.addProperty("sprite", "forge:items/bucket_base");
        sources.add(bucket);
        if (ConnectedTextures1122.sourceRegistered()) {
            com.google.gson.JsonObject tiles = new com.google.gson.JsonObject();
            tiles.addProperty("type", ConnectedTextures1122.SOURCE.toString());
            sources.add(tiles);
        }
        for (ResourceLocation id : EXTRA) {
            if (id.equals(FORGE_WHITE)) continue;
            sources.add(source(id));
        }
        atlas.add("sources", sources);
        byte[] bytes = atlas.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }
}
