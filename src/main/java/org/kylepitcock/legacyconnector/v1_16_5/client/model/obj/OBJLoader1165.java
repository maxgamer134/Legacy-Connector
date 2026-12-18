package org.kylepitcock.legacyconnector.v1_16_5.client.model.obj;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.neoforged.neoforge.client.model.obj.ObjLoader;
import net.neoforged.neoforge.client.model.obj.ObjMaterialLibrary;
import org.kylepitcock.legacyconnector.v1_18_2.client.model.IModelLoader1182;

/**
 * Forge 36's {@code OBJLoader} (NeoForge: {@link ObjLoader}). Mods call it to read an OBJ model of their own loader ({@code OBJLoader.INSTANCE.read}) or
 * a model by its settings ({@code loadModel}); the files are parsed by NeoForge's loader and kept in Forge 36's shape ({@link OBJModel1165}). Model files
 * that name Forge's own OBJ loader ({@code forge:obj}) are NeoForge's (their options are renamed when the jar is translated).
 */
public class OBJLoader1165 implements IModelLoader1182<OBJModel1165> {
    public static final OBJLoader1165 INSTANCE = new OBJLoader1165();

    private final Map<OBJModel1165.ModelSettings, OBJModel1165> modelCache = new ConcurrentHashMap<>();

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        modelCache.clear();
    }

    /** Forge 36's options of a model file ({@code model}, {@code detectCullableFaces}, {@code diffuseLighting}, {@code flip-v}, ...). */
    @Override
    public OBJModel1165 read(JsonDeserializationContext deserializationContext, JsonObject modelContents) {
        if (!modelContents.has("model")) throw new JsonParseException("OBJ Loader requires a 'model' key that points to a valid .OBJ model.");
        String modelLocation = modelContents.get("model").getAsString();
        // Forge 36's keys, or NeoForge's (an OBJ model nested in a mod's own model file was converted with the jar's resources: ObjModels1165)
        boolean detectCullableFaces = flag(modelContents, "detectCullableFaces", "automatic_culling", true);
        boolean diffuseLighting = flag(modelContents, "diffuseLighting", "shade_quads", false);
        boolean flipV = flag(modelContents, "flip-v", "flip_v", false);
        boolean ambientToFullbright = flag(modelContents, "ambientToFullbright", "emissive_ambient", true);
        String override = modelContents.has("materialLibraryOverride") ? "materialLibraryOverride" : modelContents.has("mtl_override") ? "mtl_override" : null;
        String materialLibraryOverrideLocation = override != null ? GsonHelper.getAsString(modelContents, override) : null;
        return loadModel(new OBJModel1165.ModelSettings(ResourceLocation.parse(modelLocation), detectCullableFaces, diffuseLighting, flipV,
                ambientToFullbright, materialLibraryOverrideLocation));
    }

    private static boolean flag(JsonObject json, String forge36, String neoForge, boolean fallback) {
        return GsonHelper.getAsBoolean(json, forge36, GsonHelper.getAsBoolean(json, neoForge, fallback));
    }

    /** NeoForge's loader caches its models until the next resource reload; a model read again after one is Forge 36's shape of the new one. */
    public OBJModel1165 loadModel(OBJModel1165.ModelSettings settings) {
        var parsed = ObjLoader.INSTANCE.loadModel(settings.neo());
        return modelCache.compute(settings, (s, old) -> old != null && old.parsed() == parsed ? old : new OBJModel1165(parsed, s));
    }

    /** Forge 36's {@code loadMaterialLibrary}: NeoForge's library, whose materials are Forge 36's. */
    public ObjMaterialLibrary loadMaterialLibrary(ResourceLocation materialLocation) {
        return ObjLoader.INSTANCE.loadMaterialLibrary(materialLocation);
    }
}
