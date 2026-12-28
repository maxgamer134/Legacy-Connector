package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyFinishedRecipe;

/**
 * Forge 1.20.1's conditional recipe wrapper, only as far as a data generator builds one ({@code ConditionalRecipe.builder().addCondition(..).addRecipe(..)
 * .build(consumer, id)}). Data generation does not run in the game and 1.21.1 puts conditions on the recipe itself, so the builder only records what it is
 * given and hands the wrapped recipes to the consumer unchanged.
 */
public final class ConditionalRecipe {
    private ConditionalRecipe() {
    }

    /**
     * Forge 1.20.1's serializer of the conditional wrapper ({@code {"type": "forge:conditional", "recipes": [...]}}). 1.21.1 puts conditions on the recipe
     * itself and has no wrapper, so a mod that still routes a wrapper through it (decoding, not registering) gets a clear failure instead of a link error:
     * the datapack loader skips the recipe and logs the message.
     */
    public static final net.minecraft.world.item.crafting.RecipeSerializer<net.minecraft.world.item.crafting.Recipe<?>> SERIALZIER = new Serializer();

    private static final class Serializer implements net.minecraft.world.item.crafting.RecipeSerializer<net.minecraft.world.item.crafting.Recipe<?>> {
        private static final String MESSAGE = "forge:conditional recipes are not supported on 1.21.1: put the conditions on the recipe itself";
        private static final com.mojang.serialization.MapCodec<net.minecraft.world.item.crafting.Recipe<?>> CODEC = com.mojang.serialization.MapCodec.assumeMapUnsafe(
                com.mojang.serialization.Codec.of(com.mojang.serialization.Encoder.<net.minecraft.world.item.crafting.Recipe<?>>error(MESSAGE),
                        com.mojang.serialization.Decoder.<net.minecraft.world.item.crafting.Recipe<?>>error(MESSAGE)));
        private static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, net.minecraft.world.item.crafting.Recipe<?>> STREAM =
                net.minecraft.network.codec.StreamCodec.of((buf, recipe) -> {
                    throw new UnsupportedOperationException(MESSAGE);
                }, buf -> {
                    throw new UnsupportedOperationException(MESSAGE);
                });

        @Override
        public com.mojang.serialization.MapCodec<net.minecraft.world.item.crafting.Recipe<?>> codec() {
            return CODEC;
        }

        @Override
        public net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, net.minecraft.world.item.crafting.Recipe<?>> streamCodec() {
            return STREAM;
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private final List<ICondition> conditions = new ArrayList<>();
        private final List<LegacyFinishedRecipe> recipes = new ArrayList<>();

        public Builder addCondition(ICondition condition) {
            conditions.add(condition);
            return this;
        }

        public Builder addRecipe(LegacyFinishedRecipe recipe) {
            recipes.add(recipe);
            return this;
        }

        public Builder addRecipe(Consumer<Consumer<LegacyFinishedRecipe>> callable) {
            callable.accept(recipes::add);
            return this;
        }

        public Builder setAdvancement(String namespace, String path, Object advancement) {
            return this;
        }

        public Builder setAdvancement(Object advancement) {
            return this;
        }

        /** Advancements of generated recipes are not written (1.21.1 recipes carry no advancement of their own; the recipe book unlocks through the recipe's ingredients). */
        public Builder generateAdvancement() {
            return this;
        }

        public Builder generateAdvancement(Identifier id) {
            return this;
        }

        public void build(Consumer<LegacyFinishedRecipe> consumer, String namespace, String path) {
            build(consumer, Identifier.fromNamespaceAndPath(namespace, path));
        }

        public void build(Consumer<LegacyFinishedRecipe> consumer, Identifier id) {
            for (LegacyFinishedRecipe r : recipes) consumer.accept(r);
        }
    }
}
