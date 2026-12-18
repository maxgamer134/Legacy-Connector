package org.kylepitcock.legacyconnector.loader.resource;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Model files of a Forge 1.16.5 jar that use Forge 36's OBJ loader ({@code "loader": "forge:obj"}): its options had other names and one other default
 * than the loader of Forge 1.19+ / NeoForge ({@code ObjLoader}), so the file is rewritten to the names NeoForge reads before the 1.20.1 conversion
 * ({@code DataConverter1201}) renames the loader to {@code neoforge:obj}.
 * <ul>
 * <li>{@code detectCullableFaces} (default true) is {@code automatic_culling} (default true);</li>
 * <li>{@code diffuseLighting} (default <b>false</b>) is {@code shade_quads} (default <b>true</b>): a file without it gets {@code shade_quads: false};</li>
 * <li>{@code flip-v} is {@code flip_v}; {@code ambientToFullbright} (default true) is {@code emissive_ambient} (default true);</li>
 * <li>{@code materialLibraryOverride} is {@code mtl_override}.</li>
 * </ul>
 */
public final class ObjModels1165 {
    private ObjModels1165() {}

    private static final Map<String, String> RENAMED = Map.of(
            "detectCullableFaces", "automatic_culling",
            "diffuseLighting", "shade_quads",
            "flip-v", "flip_v",
            "ambientToFullbright", "emissive_ambient",
            "materialLibraryOverride", "mtl_override");

    /** Every model file of the jar's resources, rewritten when it uses Forge 36's OBJ loader; the others as they are. */
    public static Map<String, byte[]> convertAll(Map<String, byte[]> entries, DataConverter1201.Stats stats) {
        Map<String, byte[]> out = new LinkedHashMap<>(entries.size());
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            String path = e.getKey();
            byte[] data = e.getValue();
            if (path.startsWith("assets/") && path.contains("/models/") && path.endsWith(".json")) {
                byte[] converted = convert(data);
                if (converted != data) {
                    stats.add("obj_model_1165");
                    data = converted;
                }
            }
            out.put(path, data);
        }
        return out;
    }

    /** One model file: the 1.16 OBJ options under NeoForge's names, or the same array when the file is no Forge 36 OBJ model. */
    static byte[] convert(byte[] data) {
        String text = new String(data, StandardCharsets.UTF_8);
        if (!text.contains("forge:obj")) return data;
        JsonElement root;
        try {
            root = JsonParser.parseString(text);
        } catch (RuntimeException e) {
            return data;
        }
        if (!(root instanceof JsonObject model) || !convert(model)) return data;
        return new Gson().toJson(model).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Rewrites the options of a model object in place, and of the OBJ models nested in it (the parts of a composite or a mod's own loader); true when one
     * was a Forge 36 OBJ model.
     */
    static boolean convert(JsonObject model) {
        boolean nested = false;
        for (Map.Entry<String, JsonElement> e : model.entrySet()) nested |= convertNested(e.getValue());
        if (!(model.get("loader") instanceof JsonPrimitive p) || !p.isString() || !p.getAsString().equals("forge:obj")) return nested;
        for (Map.Entry<String, String> rename : RENAMED.entrySet()) {
            JsonElement value = model.remove(rename.getKey());
            if (value != null && !model.has(rename.getValue())) model.add(rename.getValue(), value);
        }
        if (!model.has("shade_quads")) model.addProperty("shade_quads", false);
        return true;
    }

    private static boolean convertNested(JsonElement element) {
        if (element instanceof JsonObject object) return convert(object);
        boolean any = false;
        if (element instanceof com.google.gson.JsonArray array) for (JsonElement e : array) any |= convertNested(e);
        return any;
    }
}
