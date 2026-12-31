package org.kylebeep.legacyconnector.v1_12_2.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * Models of blockstate files no block owns. In 1.12 a mod could ask for {@code new ModelResourceLocation("botania:jadedamaranthus", "normal")}
 * although the name is no block (Botania's special flowers are one block with a subtile per name; their models are the blockstates of the
 * subtiles' names) and the game baked the variant of that file. Here only the files of registered blocks are converted to modern blockstates, so
 * such a location has no baked model; this bakes the variant straight from the mod's own legacy blockstate json (its model, textures and
 * rotation or Forge transform) the way the game bakes a modern variant.
 */
public final class OrphanVariants1122 {
    private static final Map<String, java.util.Optional<IBakedModel>> CACHE = new ConcurrentHashMap<>();

    private OrphanVariants1122() {}

    /** Forgets the baked variants (the models were reloaded). */
    public static void clear() {
        CACHE.clear();
    }

    /** The baked model of a legacy blockstate variant, or null when the file, the variant or its model does not exist. */
    public static IBakedModel bake(ModelResourceLocation location) {
        return CACHE.computeIfAbsent(location.toString(), key -> java.util.Optional.ofNullable(bakeNow(location))).orElse(null);
    }

    private static IBakedModel bakeNow(ModelResourceLocation location) {
        return bakeNow(location, legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.defaultTextureGetter());
    }

    static IBakedModel bakeNow(ModelResourceLocation location,
            java.util.function.Function<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite> getter) {
        // an OBJ variant: written with the generated assets and baked by the game as a standalone model (Assets1122.orphanModel)
        var generated = org.kylebeep.legacyconnector.v1_12_2.Assets1122.orphanModel(location.toString());
        if (generated != null) {
            var key = net.minecraft.client.resources.model.ModelResourceLocation.standalone(generated);
            var baking = CustomModels1122.baking();
            var modern = baking != null ? CustomModels1122.bakingModel(key) : Minecraft.getInstance().getModelManager().getModel(key);
            if (modern != null && modern != Models1122.missingModern()) return Models1122.legacy(modern);
        }
        try {
            String ns = org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(location.getNamespace());
            String path = location.getPath();
            JsonObject variant = LegacyVariants1122.resolve(read("assets/" + ns + "/blockstates/" + path + ".json"), location.getVariant());
            if (variant == null) return null;
            String model = string(variant, "model");
            if (model == null) return null;
            ResourceLocation parent = parentOf(ns, model);
            if (parent == null) return null;
            JsonObject json = new JsonObject();
            json.addProperty("parent", parent.toString());
            JsonObject textures = new JsonObject();
            if (variant.has("textures") && variant.get("textures").isJsonObject()) {
                for (var t : variant.getAsJsonObject("textures").entrySet()) {
                    if (t.getValue().isJsonPrimitive()) textures.addProperty(t.getKey(), modernTexture(ns, t.getValue().getAsString()));
                }
            }
            if (!textures.isEmpty()) json.add("textures", textures);
            JsonObject display = display(parent, variant);
            if (display != null) json.add("display", display);
            return JsonBake1122.bakeVariant(json.toString(), JsonBake1122.turnOf(state(variant)), getter);
        } catch (RuntimeException e) {
            RenderErrors1122.report("baking the blockstate variant " + location, e);
            return null;
        }
    }

    /**
     * A variant whose model is a Forge OBJ file, baked by the shim's OBJ loader with the caller's texture getter, as 1.12's variant loader did:
     * the defaults' and the variant's textures and custom data (flip-v) applied. For variants a mod asks for only while the models are baked
     * (Techguns loads its 40mm grenade's {@code techguns:grenade40mm#inventory} in ModelBakeEvent, after the generated assets were written, so no
     * standalone model of it exists: it drew the missing model, whose quads all have a side, and its entity renderer drew nothing). Null when the
     * variant does not name an OBJ file.
     */
    public static IBakedModel bakeObj(ModelResourceLocation location,
            legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState state,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat format,
            java.util.function.Function<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation,
                    legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite> getter) {
        try {
            String ns = org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(location.getNamespace());
            JsonObject variant = LegacyVariants1122.resolve(read("assets/" + ns + "/blockstates/" + location.getPath() + ".json"), location.getVariant());
            if (variant == null) return null;
            String model = string(variant, "model");
            if (model == null || !org.kylebeep.legacyconnector.v1_12_2.ObjAssets1122.isObj(model)) return null;
            int colon = model.indexOf(':');
            String modelNs = colon < 0 ? ns : org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(model.substring(0, colon));
            String name = colon < 0 ? model : model.substring(colon + 1);
            // the variant loader's folder is models/block/ (the OBJ loader also looks in models/item/)
            String path = name.startsWith("block/") || name.startsWith("item/") ? name : "block/" + name;
            legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel obj = legacyconnector.v1_12_2.net.minecraftforge.client.model.obj.OBJLoader.INSTANCE
                    .loadModel(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(modelNs, "models/" + path));
            obj = apply(obj, variant);
            var bakeGetter = getter != null ? getter : legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.defaultTextureGetter();
            // the variant's own transform (an OBJ item's hand and GUI transforms, often a tiny scale for a model made in large units) is
            // the state Forge's variant loader baked it with, on top of the caller's
            var own = legacyconnector.v1_12_2.net.minecraftforge.client.model.ForgeBlockStateV1.mcc$variantState(variant.get("transform"));
            var bakeState = state != null ? state : obj.getDefaultState();
            if (own.isPresent()) bakeState = state != null
                    ? new legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelStateComposition(state, own.get()) : own.get();
            return obj.bake(bakeState, format, bakeGetter);
        } catch (Exception | LinkageError e) {
            RenderErrors1122.report("baking the OBJ model of the blockstate variant " + location, e);
            return null;
        }
    }

    /** The variant's textures and custom data applied to a loaded model, as Forge's variant loader did. */
    private static legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel apply(
            legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel model, JsonObject variant) {
        var textures = new java.util.LinkedHashMap<String, String>();
        var custom = new java.util.LinkedHashMap<String, String>();
        if (variant.has("textures") && variant.get("textures").isJsonObject()) {
            for (var t : variant.getAsJsonObject("textures").entrySet()) if (t.getValue().isJsonPrimitive()) textures.put(t.getKey(), t.getValue().getAsString());
        }
        if (variant.has("custom") && variant.get("custom").isJsonObject()) {
            for (var c : variant.getAsJsonObject("custom").entrySet()) custom.put(c.getKey(), c.getValue().toString());
        }
        if (!textures.isEmpty()) model = model.retexture(com.google.common.collect.ImmutableMap.copyOf(textures));
        if (!custom.isEmpty()) model = model.process(com.google.common.collect.ImmutableMap.copyOf(custom));
        return model;
    }

    /**
     * The model of a blockstate variant that names a model of a mod's own loader ({@code "base": {"model": "mod:_name.core"}}, a file no json
     * describes), loaded through that loader with the variant's textures, custom data and state, as 1.12's variant loader did. Mods ask for
     * such variants by their ModelResourceLocation (a multipart block's base and pipe connections); they drew the missing cube. Null when no
     * loader takes the variant's model.
     */
    public static legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel loaderModel(ModelResourceLocation location) {
        try {
            String ns = org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(location.getNamespace());
            JsonObject variant = LegacyVariants1122.resolve(read("assets/" + ns + "/blockstates/" + location.getPath() + ".json"), location.getVariant());
            String model = variant == null ? null : string(variant, "model");
            if (model == null) return null;
            // the name as the mod wrote it first: a loader reads arguments out of it ("_pipes.con(3)")
            String written = string(variant, LegacyVariants1122.LEGACY_MODEL);
            var actual = blockModel(written == null ? model : written);
            if (written != null && legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry.mcc$loaderFor(actual) == null) actual = blockModel(model);
            if (legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry.mcc$loaderFor(actual) == null) return null;
            var loaded = apply(legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry.getModel(actual), variant);
            var state = state(variant);
            return state == null ? loaded : new Turned(loaded, state);
        } catch (Exception | LinkageError e) {
            RenderErrors1122.report("loading the model of the blockstate variant " + location, e);
            return null;
        }
    }

    /** The json model a variant names with the variant's textures, and the variant's own state (null: none); null when it names no json model. */
    public static org.apache.commons.lang3.tuple.Pair<legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel,
            legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState> jsonModel(ModelResourceLocation location) {
        try {
            String ns = org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(location.getNamespace());
            JsonObject variant = LegacyVariants1122.resolve(read("assets/" + ns + "/blockstates/" + location.getPath() + ".json"), location.getVariant());
            String model = variant == null ? null : string(variant, "model");
            if (model == null || model.contains("builtin/")) return null;
            var file = blockModel(model);
            if (legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry.mcc$loaderFor(file) != null) return null;
            var loaded = apply(legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry.getModel(
                    new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(file.getNamespace(), file.getPath().substring("models/".length()))), variant);
            int x = angle(variant, "x"), y = angle(variant, "y");
            legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState turn = x == 0 && y == 0 ? null
                    : legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelRotation.getModelRotation(x, y);
            var own = legacyconnector.v1_12_2.net.minecraftforge.client.model.ForgeBlockStateV1.mcc$variantState(variant.get("transform"));
            return org.apache.commons.lang3.tuple.Pair.of(loaded, own.isPresent() ? own.get() : turn);
        } catch (Exception | LinkageError e) {
            RenderErrors1122.report("loading the json model of the blockstate variant " + location, e);
            return null;
        }
    }

    /** The model a variant names: the variant loader's folder is models/block/ (an unqualified name is vanilla's, as in 1.12). */
    private static legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation blockModel(String name) {
        int colon = name.indexOf(':');
        return new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(colon < 0 ? "minecraft" : name.substring(0, colon),
                "models/block/" + name.substring(colon + 1));
    }

    /**
     * The textures of a blockstate variant's model: the variant's own texture overrides and those of the model it names (a mod's loader model
     * or a json model with its parents), as Forge's variant model listed them. Mods read them in TextureStitchEvent.Pre to register sprites that
     * only the variant's model uses (The Betweenlands' spike trap overlays).
     */
    public static java.util.Collection<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation> textures(ModelResourceLocation location) {
        java.util.Set<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation> out = new java.util.LinkedHashSet<>();
        try {
            String ns = org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(location.getNamespace());
            JsonObject variant = LegacyVariants1122.resolve(read("assets/" + ns + "/blockstates/" + location.getPath() + ".json"), location.getVariant());
            if (variant == null) return out;
            if (variant.has("textures") && variant.get("textures").isJsonObject()) {
                for (var t : variant.getAsJsonObject("textures").entrySet()) {
                    if (t.getValue().isJsonPrimitive() && !t.getValue().getAsString().startsWith("#")) {
                        out.add(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(t.getValue().getAsString()));
                    }
                }
            }
            String model = string(variant, "model");
            if (model == null) return out;
            int colon = model.indexOf(':');
            String modelNs = colon < 0 ? "minecraft" : model.substring(0, colon);
            String name = model.substring(colon + 1);
            var loaded = loaderModel(location);
            if (loaded != null) {
                out.addAll(loaded.getTextures());
            } else {
                out.addAll(legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry.getModel(
                        new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(modelNs, name.startsWith("block/") ? name : "block/" + name)).getTextures());
            }
        } catch (Exception | LinkageError e) {
            // a variant without a readable model has no textures
        }
        return out;
    }

    /**
     * How a variant turns or moves its model, as Forge read it: its {@code "transform"} (of the whole model, and the views of the item) or its x/y rotation;
     * null when it names neither. A tank's frame can be twelve variants of three bars, each moved to its edge of the block.
     */
    static legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState state(JsonObject variant) {
        var transform = legacyconnector.v1_12_2.net.minecraftforge.client.model.ForgeBlockStateV1.mcc$variantState(variant.get("transform"));
        if (transform.isPresent()) return transform.get();
        int x = angle(variant, "x"), y = angle(variant, "y");
        return x == 0 && y == 0 ? null : legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelRotation.getModelRotation(x, y);
    }

    private static int angle(JsonObject variant, String key) {
        return variant.has(key) && variant.get(key).isJsonPrimitive() ? Math.floorMod(variant.get(key).getAsInt(), 360) : 0;
    }

    /** A loader model whose default state is the variant's. */
    private record Turned(legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel model,
            legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState own)
            implements legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel {
        @Override
        public java.util.Collection<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation> getDependencies() {
            return model.getDependencies();
        }

        @Override
        public java.util.Collection<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation> getTextures() {
            return model.getTextures();
        }

        @Override
        public IBakedModel bake(legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState state,
                legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat format,
                java.util.function.Function<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation,
                        legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite> getter) {
            return model.bake(state, format, getter);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState getDefaultState() {
            return own;
        }
    }

    /**
     * A blockstate variant retextured by the mod ({@code getModel(mod:file#variant).retexture({...}).bake(...)}), as Forge's variant loader baked it:
     * the variant's model with the variant's textures, then the mod's, and the variant's rotation. Electroblob's Wizardry bakes each book of its
     * bookshelves so from {@code bookshelf_parts/booksN#facing=...} with a texture per book. The variant's {@code "transform"} gives the model its
     * display views: an item's override list answers such models (one per block a table was made from), and without the views they were drawn face on
     * in a slot and at full size in the hand. Null when the file, the variant or its model does not
     * exist.
     */
    public static IBakedModel bakeRetextured(ModelResourceLocation location, Map<String, String> textures, boolean uvlock,
            java.util.function.Function<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite> getter) {
        try {
            String ns = org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(location.getNamespace());
            JsonObject variant = LegacyVariants1122.resolve(read("assets/" + ns + "/blockstates/" + location.getPath() + ".json"), location.getVariant());
            if (variant == null) return null;
            String model = string(variant, "model");
            if (model == null) return null;
            ResourceLocation parent = parentOf(ns, model);
            if (parent == null) return null;
            Map<String, String> merged = new java.util.LinkedHashMap<>();
            if (variant.has("textures") && variant.get("textures").isJsonObject()) {
                for (var t : variant.getAsJsonObject("textures").entrySet()) {
                    if (t.getValue().isJsonPrimitive()) merged.put(t.getKey(), modernTexture(ns, t.getValue().getAsString()));
                }
            }
            if (textures != null) textures.forEach((k, v) -> merged.put(k, v == null || v.isEmpty() ? v : modernTexture(ns, v)));
            boolean lock = uvlock || variant.has("uvlock") && variant.get("uvlock").isJsonPrimitive() && variant.get("uvlock").getAsBoolean();
            return JsonBake1122.bake(parent, merged, JsonBake1122.turnOf(state(variant)), lock, display(parent, variant), getter != null ? getter : legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.defaultTextureGetter());
        } catch (RuntimeException e) {
            RenderErrors1122.report("baking the retextured blockstate variant " + location, e);
            return null;
        }
    }

    /**
     * The display views of the variant's Forge {@code "transform"} on a model, as a model file's {@code "display"}; null when it has none. What the
     * transform does to the whole model is not in them: the model is baked with it ({@link #state}).
     */
    static JsonObject display(ResourceLocation parent, JsonObject variant) {
        if (!variant.has("transform")) return null;
        JsonObject model = new JsonObject();
        model.addProperty("parent", parent.toString());
        org.kylebeep.legacyconnector.v1_12_2.Assets1122.addVariantViews(model, variant.get("transform"));
        return model.has("display") ? model.getAsJsonObject("display") : null;
    }

    /** The modern model location of a legacy variant's model name, or null for the ones code draws. */
    private static ResourceLocation parentOf(String ns, String model) {
        if (model.equals("builtin/generated") || model.equals("minecraft:builtin/generated") || model.equals("item/generated")) return ResourceLocation.withDefaultNamespace("item/generated");
        if (model.contains("builtin/")) return null;
        int colon = model.indexOf(':');
        String modelNs = colon < 0 ? ns : org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(model.substring(0, colon));
        String name = colon < 0 ? model : model.substring(colon + 1);
        // "_pipes.con_3_#n": a name with a part for a mod's loader is no file
        if (ResourceLocation.tryBuild(modelNs, name) == null) return null;
        var resources = Minecraft.getInstance().getResourceManager();
        for (String candidate : new String[] {"block/" + name, name, "item/" + name}) {
            var id = ResourceLocation.fromNamespaceAndPath(modelNs, candidate);
            if (resources.getResource(id.withPrefix("models/").withSuffix(".json")).isPresent()) return id;
        }
        return null;
    }

    private static String modernTexture(String ns, String ref) {
        if (ref.startsWith("#")) return ref;
        int colon = ref.indexOf(':');
        String textureNs = colon < 0 ? ns : org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(ref.substring(0, colon));
        String path = colon < 0 ? ref : ref.substring(colon + 1);
        if (path.startsWith("blocks/")) path = "block/" + path.substring(7);
        else if (path.startsWith("items/")) path = "item/" + path.substring(6);
        return textureNs + ":" + path;
    }

    private static String string(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : null;
    }

    private static JsonObject read(String path) {
        try (var in = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.open(path, Thread.currentThread().getContextClassLoader())) {
            if (in == null) return null;
            JsonElement root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            return root.isJsonObject() ? root.getAsJsonObject() : null;
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
    }
}
