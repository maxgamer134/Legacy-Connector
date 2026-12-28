package org.kylebeep.legacyconnector.core.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * A campfire recipe that leaves nothing: up to 1.20.1 a cooking recipe's result only had to be a registered item, and air is one, so mods let a campfire
 * use an item up. 1.21.1's recipe files and packets refuse an empty stack; the campfire itself takes one. (A furnace never did: there such a recipe never ran.)
 * The loader names this type in place of {@code minecraft:campfire_cooking} when the result is air.
 */
public final class CampfireNothingRecipe extends CampfireCookingRecipe {
    public static final DeferredRegister<RecipeSerializer<?>> REGISTER = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "legacyconnector");
    public static final MapCodec<CampfireNothingRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.optionalFieldOf("group", "").forGetter(CampfireNothingRecipe::group),
            CookingBookCategory.CODEC.fieldOf("category").orElse(CookingBookCategory.MISC).forGetter(CampfireNothingRecipe::category),
            Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(r -> r.getIngredients().get(0)),
            Codec.FLOAT.fieldOf("experience").orElse(0.0F).forGetter(CampfireNothingRecipe::experience),
            Codec.INT.fieldOf("cookingtime").orElse(100).forGetter(CampfireNothingRecipe::cookingTime)).apply(i, CampfireNothingRecipe::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, CampfireNothingRecipe> STREAM = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, CampfireNothingRecipe::group,
            ByteBufCodecs.VAR_INT.map(n -> CookingBookCategory.values()[n], CookingBookCategory::ordinal), CampfireNothingRecipe::category,
            Ingredient.CONTENTS_STREAM_CODEC, r -> r.getIngredients().get(0),
            ByteBufCodecs.FLOAT, CampfireNothingRecipe::experience,
            ByteBufCodecs.VAR_INT, CampfireNothingRecipe::cookingTime, CampfireNothingRecipe::new);
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<CampfireNothingRecipe>> SERIALIZER =
            REGISTER.register("campfire_nothing", () -> new RecipeSerializer<>() {
                @Override
                public MapCodec<CampfireNothingRecipe> codec() {
                    return CODEC;
                }

                @Override
                public StreamCodec<RegistryFriendlyByteBuf, CampfireNothingRecipe> streamCodec() {
                    return STREAM;
                }
            });

    public CampfireNothingRecipe(String group, CookingBookCategory category, Ingredient ingredient, float experience, int cookingTime) {
        super(group, category, ingredient, ItemStack.EMPTY, experience, cookingTime);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }
}
