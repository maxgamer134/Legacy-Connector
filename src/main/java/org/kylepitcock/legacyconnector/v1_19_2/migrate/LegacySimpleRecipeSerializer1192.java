package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * {@code SimpleRecipeSerializer} (1.19.2, a serializer of recipes made from their id alone, for any recipe type: special crafting recipes, a mod's
 * smithing or cooking recipe). 1.19.3 replaced it with {@code SimpleCraftingRecipeSerializer}, which serves crafting recipes only (it reads and sends
 * their book category), so a 1.19.2 mod's serializer of another recipe type cannot be one. As in 1.19.2 the recipe's data and network forms hold
 * nothing: the recipe is made from the factory. 1.21.1 recipes no longer know their id (the recipe manager keeps it), so the factory gets a placeholder,
 * as {@code Recipes1192} gives the other 1.19.2 recipe constructors.
 */
public class LegacySimpleRecipeSerializer1192<T extends Recipe<?>> implements RecipeSerializer<T> {
    static final ResourceLocation UNKNOWN = ResourceLocation.fromNamespaceAndPath("legacyconnector", "unknown");

    private final Function<ResourceLocation, T> factory;
    private final MapCodec<T> codec;
    private final StreamCodec<RegistryFriendlyByteBuf, T> streamCodec;

    public LegacySimpleRecipeSerializer1192(Function<ResourceLocation, T> factory) {
        this.factory = factory;
        this.codec = MapCodec.unit(() -> factory.apply(UNKNOWN));
        this.streamCodec = StreamCodec.of((buffer, recipe) -> {}, buffer -> factory.apply(UNKNOWN));
    }

    @Override
    public MapCodec<T> codec() {
        return codec;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, T> streamCodec() {
        return streamCodec;
    }

    /** {@code fromJson(id, json)} (1.19.2): the recipe the factory makes (its JSON holds nothing else). */
    public T fromJson(ResourceLocation id, JsonObject json) {
        return factory.apply(id);
    }

    /** {@code fromNetwork(id, buffer)} (1.19.2): the recipe the factory makes (nothing is sent). */
    public T fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
        return factory.apply(id);
    }

    /** {@code toNetwork(buffer, recipe)} (1.19.2): nothing is sent. */
    public void toNetwork(FriendlyByteBuf buffer, T recipe) {
    }
}
