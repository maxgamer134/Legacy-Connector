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
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingRecipeParams;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import org.kylebeep.legacyconnector.v1_20_1.compat.create.FluidIngredients1201;

/**
 * Create's {@code ProcessingRecipeSerializer} of 1.20.1, for an add-on's recipe type: made directly or subclassed. It reads and writes the common
 * fields and then has the recipe read and write its own ({@code readAdditional}, {@code writeAdditional}); a subclass may replace either form as a whole. The
 * codecs Create 6 asks for go through these methods, as for any other 1.20.1 serializer ({@link RecipeCompat#codec}, {@link RecipeCompat#streamCodec}).
 */
public class LegacyProcessingRecipeSerializer<R extends StandardProcessingRecipe<?>> extends StandardProcessingRecipe.Serializer<R> {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Recipes");

    private final StandardProcessingRecipe.Factory<R> factory;
    private volatile MapCodec<R> codec;
    private volatile StreamCodec<RegistryFriendlyByteBuf, R> streamCodec;

    public LegacyProcessingRecipeSerializer(StandardProcessingRecipe.Factory<R> factory) {
        super(factory);
        this.factory = factory;
    }

    public StandardProcessingRecipe.Factory<R> getFactory() {
        return factory;
    }

    /** Through the interface 1.20.1's factory is: an add-on's factory class has that method only. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private ProcessingRecipe<?, ?> create(LegacyProcessingRecipeParams params) {
        return ((ProcessingRecipe.Factory) factory).create(params);
    }

    // ---- what an add-on overrides

    protected void writeToJson(JsonObject json, ProcessingRecipe<?, ?> recipe) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, MigrateContext.registries());
        JsonObject common = ProcessingRecipeParams.CODEC.codec().encodeStart(ops, recipe.getParams()).getOrThrow(IllegalStateException::new).getAsJsonObject();
        // Create writes the items first, then the fluids; a recipe whose own getter tells another number is left as Create wrote it
        JsonArray in = common.getAsJsonArray("ingredients"), out = common.getAsJsonArray("results");
        int i = recipe.getIngredients().size();
        if (in.size() == i + recipe.getFluidIngredients().size()) {
            for (var fluid : recipe.getFluidIngredients()) FluidIngredients1201.keepNumberKinds(in.get(i++), FluidIngredients1201.customData(fluid));
        }
        i = 0;
        if (out.size() == recipe.getRollableResults().size() + recipe.getFluidResults().size()) {
            for (var item : recipe.getRollableResults()) FluidIngredients1201.keepNumberKinds(out.get(i++), item.getStack().get(DataComponents.CUSTOM_DATA));
            for (var fluid : recipe.getFluidResults()) FluidIngredients1201.keepNumberKinds(out.get(i++), fluid.get(DataComponents.CUSTOM_DATA));
        }
        for (Map.Entry<String, JsonElement> e : common.entrySet()) {
            json.add(switch (e.getKey()) {
                case "processing_time" -> "processingTime";
                case "heat_requirement" -> "heatRequirement";
                default -> e.getKey();
            }, e.getValue());
        }
        if (recipe instanceof LegacyProcessingRecipe<?> legacy) legacy.writeAdditional(json);
    }

    protected ProcessingRecipe<?, ?> readFromJson(ResourceLocation id, JsonObject json) {
        ProcessingRecipe<?, ?> recipe = create(LegacyProcessingRecipeParams.fromJson(id, json));
        // 1.20.1 logged these and kept the recipe
        for (String problem : recipe.validate()) LOG.warn("Recipe {}: {}", id, problem);
        if (recipe instanceof LegacyProcessingRecipe<?> legacy) legacy.readAdditional(json);
        return recipe;
    }

    protected void writeToBuffer(FriendlyByteBuf buffer, ProcessingRecipe<?, ?> recipe) {
        RecipeSerializerCompat.writeNetwork(ProcessingRecipeParams.STREAM_CODEC, buffer, recipe.getParams());
        if (recipe instanceof LegacyProcessingRecipe<?> legacy) legacy.writeAdditional(buffer);
    }

    protected ProcessingRecipe<?, ?> readFromBuffer(ResourceLocation id, FriendlyByteBuf buffer) {
        LegacyProcessingRecipeParams params = new LegacyProcessingRecipeParams(id);
        RecipeSerializerCompat.readNetwork(StreamCodec.<RegistryFriendlyByteBuf, Object>of((b, p) -> {}, b -> {
            params.read(b);
            return params;
        }), buffer);
        ProcessingRecipe<?, ?> recipe = create(params);
        if (recipe instanceof LegacyProcessingRecipe<?> legacy) legacy.readAdditional(buffer);
        return recipe;
    }

    // ---- 1.20.1's methods, by which RecipeCompat knows the serializer for an old one

    public final void write(JsonObject json, ProcessingRecipe<?, ?> recipe) {
        writeToJson(json, recipe);
    }

    public final ProcessingRecipe<?, ?> fromJson(ResourceLocation id, JsonObject json) {
        return readFromJson(id, json);
    }

    public final void toNetwork(FriendlyByteBuf buffer, Recipe<?> recipe) {
        writeToBuffer(buffer, (ProcessingRecipe<?, ?>) recipe);
    }

    public final ProcessingRecipe<?, ?> fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
        return readFromBuffer(id, buffer);
    }

    // ---- 1.21.1's

    @Override
    public MapCodec<R> codec() {
        if (codec == null) codec = new JsonForm();
        return codec;
    }

    @Override
    @SuppressWarnings("unchecked")
    public StreamCodec<RegistryFriendlyByteBuf, R> streamCodec() {
        if (streamCodec == null) streamCodec = RecipeCompat.streamCodec(this);
        return streamCodec;
    }

    private final class JsonForm extends MapCodec<R> {
        @SuppressWarnings("unchecked")
        private final MapCodec<R> reader = RecipeCompat.codec(LegacyProcessingRecipeSerializer.this);

        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return reader.keys(ops);
        }

        @Override
        public <T> DataResult<R> decode(DynamicOps<T> ops, MapLike<T> input) {
            return reader.decode(ops, input);
        }

        @Override
        public <T> RecordBuilder<T> encode(R recipe, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            JsonObject json = new JsonObject();
            try {
                write(json, recipe);
            } catch (RuntimeException e) {
                return prefix.withErrorsFrom(DataResult.error(() -> "The recipe could not be written: " + e));
            }
            for (Map.Entry<String, JsonElement> e : json.entrySet()) prefix.add(e.getKey(), JsonOps.INSTANCE.convertTo(ops, e.getValue()));
            return prefix;
        }
    }
}
