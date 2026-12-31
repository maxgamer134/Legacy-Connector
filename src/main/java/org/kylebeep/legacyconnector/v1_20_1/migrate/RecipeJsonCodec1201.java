package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.resources.RegistryOps;

/**
 * A 1.21.1 recipe codec over a reader and a writer of the recipe file's JSON, for a 1.20.1 recipe base whose subclasses read and write keys of their own
 * ({@code readAdditional(JsonObject)} of Create's processing recipes). A reader that throws fails its recipe with the message, as 1.20.1's recipe manager
 * did.
 */
final class RecipeJsonCodec1201<R> extends MapCodec<R> {
    interface Reader<R> {
        R read(DynamicOps<JsonElement> ops, JsonObject json);
    }

    interface Writer<R> {
        void write(DynamicOps<JsonElement> ops, JsonObject json, R recipe);
    }

    private final MapCodec<R> modern;
    private final Reader<R> reader;
    private final Writer<R> writer;

    RecipeJsonCodec1201(MapCodec<R> modern, Reader<R> reader, Writer<R> writer) {
        this.modern = modern;
        this.reader = reader;
        this.writer = writer;
    }

    private static DynamicOps<JsonElement> jsonOps(DynamicOps<?> ops) {
        return ops instanceof RegistryOps<?> registry ? registry.withParent(JsonOps.INSTANCE) : MigrateContext.registries().createSerializationContext(JsonOps.INSTANCE);
    }

    @Override
    public <T> Stream<T> keys(DynamicOps<T> ops) {
        return modern.keys(ops);
    }

    @Override
    public <T> DataResult<R> decode(DynamicOps<T> ops, MapLike<T> input) {
        JsonObject json = new JsonObject();
        input.entries().forEach(e -> ops.getStringValue(e.getFirst()).result()
                .ifPresent(key -> json.add(key, e.getSecond() instanceof JsonElement j ? j : ops.convertTo(JsonOps.INSTANCE, e.getSecond()))));
        try {
            R recipe = reader.read(jsonOps(ops), json);
            return recipe != null ? DataResult.success(recipe) : DataResult.error(() -> "The recipe serializer read no recipe");
        } catch (RuntimeException e) {
            return DataResult.error(e::toString);
        }
    }

    @Override
    public <T> RecordBuilder<T> encode(R recipe, DynamicOps<T> ops, RecordBuilder<T> prefix) {
        JsonObject json = new JsonObject();
        try {
            writer.write(jsonOps(ops), json, recipe);
        } catch (RuntimeException e) {
            return prefix.withErrorsFrom(DataResult.error(e::toString));
        }
        for (Map.Entry<String, JsonElement> e : json.entrySet()) prefix.add(e.getKey(), JsonOps.INSTANCE.convertTo(ops, e.getValue()));
        return prefix;
    }

    /**
     * A processing recipe as Create 0.5 / 6.0 for 1.20.1 wrote it, in the keys Create 6 for 1.21.1 reads: {@code processingTime} and {@code heatRequirement} in snake
     * case, a fluid ingredient ({@code fluid} or {@code fluidTag} with its amount) as NeoForge's typed one, results by {@code id} with their NBT as custom
     * data. What is in the new form already stays. The files of Create's own recipe types are converted when the jar is translated; an addon's own
     * type is only known here, by its serializer.
     */
    static JsonObject modernProcessing(JsonObject json) {
        JsonObject out = json.deepCopy();
        rename(out, "processingTime", "processing_time");
        rename(out, "heatRequirement", "heat_requirement");
        if (out.get("ingredients") instanceof JsonArray list) {
            for (JsonElement e : list) if (e instanceof JsonObject o) fluidIngredient(o);
        }
        if (out.get("results") instanceof JsonArray list) {
            for (int i = 0; i < list.size(); i++) if (list.get(i) instanceof JsonObject o) list.set(i, result(o));
        }
        return out;
    }

    private static void fluidIngredient(JsonObject o) {
        if (o.has("type")) return;
        if (o.has("fluidTag")) {
            o.addProperty("type", "neoforge:tag");
            rename(o, "fluidTag", "tag");
        } else if (o.has("fluid")) {
            o.addProperty("type", "neoforge:single");
        }
    }

    private static JsonObject result(JsonObject o) {
        if (o.has("id")) return o;
        if (o.has("fluid")) o.add("item", o.remove("fluid"));
        if (!o.has("item")) return o;
        JsonObject holder = new JsonObject();
        holder.add("result", o);
        return RecipeSerializerCompat.legacyResult(holder).getAsJsonObject("result");
    }

    private static void rename(JsonObject o, String from, String to) {
        if (o.has(from) && !o.has(to)) o.add(to, o.remove(from));
    }
}
