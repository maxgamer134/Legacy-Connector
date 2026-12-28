package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RecipeSerializerCompat;

import java.util.stream.Stream;

/**
 * The smithing recipe of 1.19.2 and older ({@code minecraft:smithing}: base + addition, no template) under its old id. 1.20 replaced it with
 * {@code minecraft:smithing_transform}; recipe files in a mod jar are rewritten at translation time ({@code Data1192}), but recipes made while the
 * game runs are not: a script mod's recipe event (KubeJS 1.18.2 looks the serializer up by this id and stops its whole recipe load without it) and
 * the recipe files of a 1.18.2/1.19.2 data pack in the world folder. This serializer reads the old shape into a {@link SmithingTransformRecipe} with
 * an empty template (the old recipe had no template slot), so the recipe the game keeps is the vanilla one and its own serializer writes it.
 */
public final class LegacySmithingSerializer1192 implements RecipeSerializer<SmithingTransformRecipe> {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("minecraft", "smithing");
    public static final LegacySmithingSerializer1192 INSTANCE = new LegacySmithingSerializer1192();

    private LegacySmithingSerializer1192() {
    }

    /**
     * Registers the serializer as {@code minecraft:smithing} while the in-place Forge pipeline is on ({@code experimental.forge1201}, on by default). Not keyed
     * by the mods found: the recipe serializer registry is synced, and a client with a client-only legacy mod would otherwise hold an entry the server lacks.
     */
    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterEvent e) -> e.register(Registries.RECIPE_SERIALIZER, helper -> helper.register(ID, INSTANCE)));
    }

    /** A recipe object in the 1.19.2 shape as the 1.21.1 smithing transform: an empty template and the 1.21.1 result stack. */
    public static JsonObject modernShape(JsonObject legacy) {
        JsonObject out = RecipeSerializerCompat.legacyResult(legacy).deepCopy();
        out.addProperty("type", "minecraft:smithing_transform");
        if (!out.has("template")) out.add("template", new JsonArray());
        return out;
    }

    private static final MapCodec<SmithingTransformRecipe> CODEC = new MapCodec<>() {
        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return modern().keys(ops);
        }

        @Override
        public <T> DataResult<SmithingTransformRecipe> decode(DynamicOps<T> ops, MapLike<T> input) {
            JsonElement json = ops.convertTo(JsonOps.INSTANCE, ops.createMap(input.entries()));
            if (!json.isJsonObject()) return DataResult.error(() -> "Not a recipe object: " + json);
            JsonObject modern = modernShape(json.getAsJsonObject());
            modern.remove("type");
            T converted = JsonOps.INSTANCE.convertTo(ops, modern);
            return ops.getMap(converted).flatMap(map -> modern().decode(ops, map));
        }

        @Override
        public <T> RecordBuilder<T> encode(SmithingTransformRecipe input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            return modern().encode(input, ops, prefix);
        }
    };

    @SuppressWarnings("unchecked")
    private static MapCodec<SmithingTransformRecipe> modern() {
        return (MapCodec<SmithingTransformRecipe>) (MapCodec<?>) RecipeSerializer.SMITHING_TRANSFORM.codec();
    }

    @Override
    public MapCodec<SmithingTransformRecipe> codec() {
        return CODEC;
    }

    @Override
    @SuppressWarnings("unchecked")
    public StreamCodec<RegistryFriendlyByteBuf, SmithingTransformRecipe> streamCodec() {
        return (StreamCodec<RegistryFriendlyByteBuf, SmithingTransformRecipe>) (StreamCodec<?, ?>) RecipeSerializer.SMITHING_TRANSFORM.streamCodec();
    }
}
