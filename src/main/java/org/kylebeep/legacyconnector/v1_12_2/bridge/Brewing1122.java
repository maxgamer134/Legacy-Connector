package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionHelper;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionType;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils;
import legacyconnector.v1_12_2.net.minecraftforge.common.brewing.BrewingRecipe;
import legacyconnector.v1_12_2.net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.common.brewing.IBrewingRecipe;
import legacyconnector.v1_12_2.net.minecraftforge.common.brewing.VanillaBrewingRecipe;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy brewing into the modern brewing stand: when the server builds its brewing table, every potion mix of {@link PotionHelper} and every
 * Forge {@link BrewingRecipeRegistry} recipe a 1.12.2 mod added becomes a modern mix or brewing recipe. Mixes between potion types are
 * plain modern mixes; everything else is matched through the legacy objects.
 */
public final class Brewing1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Brewing");
    private static boolean listening;

    private Brewing1122() {}

    public static synchronized void ensureListener() {
        if (listening) return;
        listening = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(RegisterBrewingRecipesEvent.class, Brewing1122::register);
    }

    private static void register(RegisterBrewingRecipesEvent event) {
        var builder = event.getBuilder();
        int mixes = 0, recipes = 0;
        // containers mods added to PotionHelper.POTION_ITEMS (the vanilla bottles are the modern defaults)
        for (var ingredient : java.util.List.copyOf(PotionHelper.POTION_ITEMS)) {
            try {
                for (ItemStack s : ingredient.mcc$listedStacks()) {
                    var item = Stacks1122.toModern(s).getItem();
                    if (item != net.minecraft.world.item.Items.AIR && item != net.minecraft.world.item.Items.POTION && item != net.minecraft.world.item.Items.SPLASH_POTION
                            && item != net.minecraft.world.item.Items.LINGERING_POTION) {
                        builder.addContainer(item);
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Cannot add a legacy potion container: {}", e.toString());
            }
        }
        for (PotionHelper.MixPredicate<PotionType> mix : PotionHelper.mcc$mixes()) {
            try {
                var from = mix.mcc$input() == null ? null : mix.mcc$input().mcc$modern();
                var to = mix.mcc$output() == null ? null : mix.mcc$output().mcc$modern();
                var reagents = from == null || to == null ? java.util.Set.<net.minecraft.world.item.Item>of() : items(mix.reagent);
                if (!reagents.isEmpty()) {
                    for (var item : reagents) builder.addMix(from, item, to);
                } else {
                    builder.addRecipe(new LegacyMix(mix));
                }
                mixes++;
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Cannot add a legacy potion mix: {}", e.toString());
            }
        }
        for (PotionHelper.MixPredicate<Item> mix : java.util.List.copyOf(PotionHelper.POTION_ITEM_CONVERSIONS)) {
            // the game's own two (gunpowder, dragon's breath) are the modern game's too
            if (mix.mcc$input() == null || mix.mcc$output() == null || mix.mcc$input().mcc$vanillaModern != null && mix.mcc$output().mcc$vanillaModern != null
                    && gameChange(mix)) continue;
            builder.addRecipe(new LegacyChange(mix));
            mixes++;
        }
        builder.addRecipe(new TagOnlyBottle());
        for (IBrewingRecipe recipe : BrewingRecipeRegistry.getRecipes()) {
            if (recipe instanceof VanillaBrewingRecipe) continue;
            try {
                if (recipe instanceof BrewingRecipe simple && simple.getInput().mcc$rawDamage() != 32767 && simple.getIngredient().mcc$rawDamage() != 32767) {
                    // stack to stack: a plain modern recipe (recipe viewers show it); potion inputs match on their components
                    var input = org.kylebeep.legacyconnector.core.LegacyStackData.withoutCaps(Stacks1122.toModern(simple.getInput()));
                    var ingredient = org.kylebeep.legacyconnector.core.LegacyStackData.withoutCaps(Stacks1122.toModern(simple.getIngredient()));
                    var output = Stacks1122.toModern(simple.getOutput());
                    if (!input.isEmpty() && !ingredient.isEmpty() && !output.isEmpty()) {
                        builder.addRecipe(net.neoforged.neoforge.common.crafting.DataComponentIngredient.of(false, input),
                                net.neoforged.neoforge.common.crafting.DataComponentIngredient.of(false, ingredient), output);
                        recipes++;
                        continue;
                    }
                }
                builder.addRecipe(new LegacyRecipe(recipe));
                recipes++;
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Cannot add a legacy brewing recipe {}: {}", recipe.getClass().getName(), e.toString());
            }
        }
        if (mixes + recipes > 0) LOG.info("Added {} legacy potion mixes and {} legacy brewing recipes to the brewing stand", mixes, recipes);
    }

    /** The modern items that are all of what {@code reagent} takes; none when only its own code knows. */
    private static java.util.Set<net.minecraft.world.item.Item> items(Ingredient reagent) {
        java.util.Set<net.minecraft.world.item.Item> out = new java.util.LinkedHashSet<>();
        if (RecipeBridge1122.ownMatching(reagent)) return out;
        for (ItemStack[] stacks : new ItemStack[][] {reagent.mcc$listedStacks(), reagent.getMatchingStacks()}) {
            for (ItemStack s : stacks) {
                if (s == null || s.isEmpty()) continue;
                // one damage value of a tool: the modern item alone does not say it
                if (s.mcc$rawDamage() != 32767 && s.getItem().isDamageable()) return java.util.Set.of();
                var item = Stacks1122.toModern(s).getItem();
                if (item != net.minecraft.world.item.Items.AIR) out.add(item);
            }
        }
        return out;
    }

    /** Whether the change of bottle is one the modern game makes itself. */
    private static boolean gameChange(PotionHelper.MixPredicate<Item> mix) {
        var from = mix.mcc$input().mcc$vanillaModern;
        var to = mix.mcc$output().mcc$vanillaModern;
        var with = from == net.minecraft.world.item.Items.POTION && to == net.minecraft.world.item.Items.SPLASH_POTION ? net.minecraft.world.item.Items.GUNPOWDER
                : from == net.minecraft.world.item.Items.SPLASH_POTION && to == net.minecraft.world.item.Items.LINGERING_POTION ? net.minecraft.world.item.Items.DRAGON_BREATH : null;
        return with != null && items(mix.reagent).equals(java.util.Set.of(with));
    }

    /** One bottle brewed into another a mod added (as gunpowder makes a splash potion): the potion stays. */
    private record LegacyChange(PotionHelper.MixPredicate<Item> mix) implements net.neoforged.neoforge.common.brewing.IBrewingRecipe {
        @Override
        public boolean isInput(net.minecraft.world.item.ItemStack input) {
            return !input.isEmpty() && Stacks1122.fromModern(input).getItem() == mix.mcc$input();
        }

        @Override
        public boolean isIngredient(net.minecraft.world.item.ItemStack ingredient) {
            return !ingredient.isEmpty() && mix.reagent.apply(Stacks1122.fromModern(ingredient));
        }

        @Override
        public net.minecraft.world.item.ItemStack getOutput(net.minecraft.world.item.ItemStack input, net.minecraft.world.item.ItemStack ingredient) {
            if (!isInput(input) || !isIngredient(ingredient)) return net.minecraft.world.item.ItemStack.EMPTY;
            return Stacks1122.toModern(PotionUtils.addPotionToItemStack(new ItemStack(mix.mcc$output()), PotionUtils.getPotionFromItem(Stacks1122.fromModern(input))));
        }
    }

    /**
     * A bottle that names a mod's potion type in its tag alone, as the ones saved before these types were potions of the game. The mixes above go by the
     * game's potion, which it lacks: here the same mixes are looked up by the type ({@code PotionHelper.doReaction}), and what comes out has the potion.
     */
    private record TagOnlyBottle() implements net.neoforged.neoforge.common.brewing.IBrewingRecipe {
        /** The type of such a bottle, or null for any other stack. */
        private static PotionType type(net.minecraft.world.item.ItemStack input) {
            if (input.isEmpty() || input.getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                    net.minecraft.world.item.alchemy.PotionContents.EMPTY).potion().isPresent()) return null;
            ItemStack legacy = Stacks1122.fromModern(input);
            if (!PotionHelper.IS_POTION_ITEM.apply(legacy)) return null;
            PotionType type = PotionUtils.getPotionFromItem(legacy);
            return org.kylebeep.legacyconnector.v1_12_2.entity.PotionTypes1122.holder(type) == null ? null : type;
        }

        @Override
        public boolean isInput(net.minecraft.world.item.ItemStack input) {
            return type(input) != null;
        }

        @Override
        public boolean isIngredient(net.minecraft.world.item.ItemStack ingredient) {
            if (ingredient.isEmpty()) return false;
            ItemStack reagent = Stacks1122.fromModern(ingredient);
            for (var mix : java.util.List.copyOf(PotionHelper.POTION_ITEM_CONVERSIONS)) if (mix.reagent.apply(reagent)) return true;
            for (var mix : PotionHelper.mcc$mixes()) if (mix.reagent.apply(reagent)) return true;
            return false;
        }

        @Override
        public net.minecraft.world.item.ItemStack getOutput(net.minecraft.world.item.ItemStack input, net.minecraft.world.item.ItemStack ingredient) {
            PotionType type = ingredient.isEmpty() ? null : type(input);
            if (type == null) return net.minecraft.world.item.ItemStack.EMPTY;
            Item bottle = Stacks1122.fromModern(input).getItem();
            ItemStack reagent = Stacks1122.fromModern(ingredient);
            for (var mix : java.util.List.copyOf(PotionHelper.POTION_ITEM_CONVERSIONS)) {
                if (mix.mcc$input() == bottle && mix.mcc$output() != null && mix.reagent.apply(reagent)) {
                    return Stacks1122.toModern(PotionUtils.addPotionToItemStack(new ItemStack(mix.mcc$output()), type));
                }
            }
            for (var mix : PotionHelper.mcc$mixes()) {
                if (mix.mcc$input() == type && mix.reagent.apply(reagent)) return Stacks1122.toModern(PotionUtils.addPotionToItemStack(new ItemStack(bottle), mix.mcc$output()));
            }
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
    }

    /** A potion mix whose reagent only its own code knows, or of a type with no modern potion: matched on the legacy stacks. */
    private record LegacyMix(PotionHelper.MixPredicate<PotionType> mix) implements net.neoforged.neoforge.common.brewing.IBrewingRecipe {
        @Override
        public boolean isInput(net.minecraft.world.item.ItemStack input) {
            if (input.isEmpty()) return false;
            ItemStack legacy = Stacks1122.fromModern(input);
            return PotionHelper.IS_POTION_ITEM.apply(legacy) && PotionUtils.getPotionFromItem(legacy) == mix.mcc$input();
        }

        @Override
        public boolean isIngredient(net.minecraft.world.item.ItemStack ingredient) {
            return !ingredient.isEmpty() && mix.reagent.apply(Stacks1122.fromModern(ingredient));
        }

        @Override
        public net.minecraft.world.item.ItemStack getOutput(net.minecraft.world.item.ItemStack input, net.minecraft.world.item.ItemStack ingredient) {
            if (!isInput(input) || !isIngredient(ingredient)) return net.minecraft.world.item.ItemStack.EMPTY;
            return Stacks1122.toModern(PotionUtils.addPotionToItemStack(new ItemStack(Stacks1122.fromModern(input).getItem()), mix.mcc$output()));
        }
    }

    /** A Forge brewing recipe of a legacy mod, asked through legacy stacks. */
    private record LegacyRecipe(IBrewingRecipe recipe) implements net.neoforged.neoforge.common.brewing.IBrewingRecipe {
        @Override
        public boolean isInput(net.minecraft.world.item.ItemStack input) {
            return !input.isEmpty() && recipe.isInput(Stacks1122.fromModern(input));
        }

        @Override
        public boolean isIngredient(net.minecraft.world.item.ItemStack ingredient) {
            return !ingredient.isEmpty() && recipe.isIngredient(Stacks1122.fromModern(ingredient));
        }

        @Override
        public net.minecraft.world.item.ItemStack getOutput(net.minecraft.world.item.ItemStack input, net.minecraft.world.item.ItemStack ingredient) {
            if (input.isEmpty() || ingredient.isEmpty()) return net.minecraft.world.item.ItemStack.EMPTY;
            return Stacks1122.toModern(recipe.getOutput(Stacks1122.fromModern(input), Stacks1122.fromModern(ingredient)));
        }
    }
}
