package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * Create's {@code ProcessingRecipeSerializer} of 1.20.1 on Create 6 for 1.21.1: the serializer an addon makes for its own recipe class, or subclasses
 * ({@code Mc1201Migration.swapProcessingRecipeSuper}). As in 1.20.1 a recipe is read by {@link #readFromJson} or {@link #readFromBuffer} and written by
 * {@link #writeToJson} and {@link #writeToBuffer}, which a subclass may override; the standard fields go through Create 6's codecs, then the recipe
 * class reads or writes its own ({@code readAdditional}, {@code writeAdditional}: the energy an energising recipe needs, a machine's extra settings).
 */
public class LegacyProcessingRecipeSerializer<R extends StandardProcessingRecipe<?>> extends StandardProcessingRecipe.Serializer<R> {
    /** The file being read on a thread: the JSON handed to {@link #readFromJson}, the same recipe as the data converter left it, and the ops to read it with. */
    private record File(JsonObject shown, JsonObject converted, DynamicOps<JsonElement> ops) {}

    private static final ThreadLocal<File> READING = new ThreadLocal<>();

    private final MapCodec<R> codec;
    private final StreamCodec<RegistryFriendlyByteBuf, R> streamCodec;

    public LegacyProcessingRecipeSerializer(StandardProcessingRecipe.Factory<R> factory) {
        super(factory);
        codec = new RecipeJsonCodec1201<>(super.codec(), this::readFile, (ops, json, recipe) -> writeToJson(json, recipe));
        streamCodec = StreamCodec.of((buf, recipe) -> writeToBuffer(buf, recipe), this::readBuffer);
    }

    @Override
    public MapCodec<R> codec() {
        return codec;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, R> streamCodec() {
        return streamCodec;
    }

    @SuppressWarnings("unchecked")
    private R readFile(DynamicOps<JsonElement> ops, JsonObject json) {
        JsonObject shown = RecipeCompat.legacyView(json);
        File before = READING.get();
        READING.set(new File(shown, json, ops));
        try {
            return (R) readFromJson(RecipeCompat.idForSerializer(), shown);
        } finally {
            if (before == null) READING.remove(); else READING.set(before);
        }
    }

    @SuppressWarnings("unchecked")
    private R readBuffer(RegistryFriendlyByteBuf buf) {
        return (R) readFromBuffer(RecipeCompat.idForSerializer(), buf);
    }

    protected ProcessingRecipe<?, ?> readFromJson(ResourceLocation id, JsonObject json) {
        File file = READING.get();
        boolean reading = file != null && file.shown == json;
        DynamicOps<JsonElement> ops = file != null ? file.ops : MigrateContext.registries().createSerializationContext(JsonOps.INSTANCE);
        ProcessingRecipe<?, ?> recipe = super.codec().codec().parse(ops, RecipeJsonCodec1201.modernProcessing(reading ? file.converted : json))
                .getOrThrow(JsonParseException::new);
        if (recipe instanceof LegacyProcessingRecipe<?> own) {
            own.legacyconnector$setId(id);
            own.readAdditional(json);
        }
        return recipe;
    }

    @SuppressWarnings("unchecked")
    protected void writeToJson(JsonObject json, ProcessingRecipe<?, ?> recipe) {
        JsonElement standard = super.codec().codec().encodeStart(MigrateContext.registries().createSerializationContext(JsonOps.INSTANCE), (R) recipe)
                .getOrThrow(JsonParseException::new);
        standard.getAsJsonObject().entrySet().forEach(e -> json.add(e.getKey(), e.getValue()));
        if (recipe instanceof LegacyProcessingRecipe<?> own) own.writeAdditional(json);
    }

    protected ProcessingRecipe<?, ?> readFromBuffer(ResourceLocation id, FriendlyByteBuf buffer) {
        ProcessingRecipe<?, ?> recipe = (ProcessingRecipe<?, ?>) RecipeSerializerCompat.readNetwork(super.streamCodec(), buffer);
        if (recipe instanceof LegacyProcessingRecipe<?> own) {
            own.legacyconnector$setId(id);
            own.readAdditional(buffer);
        }
        return recipe;
    }

    protected void writeToBuffer(FriendlyByteBuf buffer, ProcessingRecipe<?, ?> recipe) {
        RecipeSerializerCompat.writeNetwork(super.streamCodec(), buffer, recipe);
        if (recipe instanceof LegacyProcessingRecipe<?> own) own.writeAdditional(buffer);
    }
}
