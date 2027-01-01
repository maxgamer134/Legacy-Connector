package legacyconnector.v1_12_2.net.minecraft.advancements.critereon;

import legacyconnector.v1_12_2.net.minecraft.advancements.ICriterionTrigger;
import legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * Vanilla's recipe_unlocked trigger. Mods fire it themselves; it fires the modern trigger, whose listeners are the modern advancements.
 * Listeners added here are not used.
 */
public class RecipeUnlockedTrigger implements ICriterionTrigger<RecipeUnlockedTrigger.Instance> {
    private static final ResourceLocation ID = new ResourceLocation("recipe_unlocked");

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    public void addListener(PlayerAdvancements playerAdvancementsIn, ICriterionTrigger.Listener<Instance> listener) {
    }

    @Override
    public void removeListener(PlayerAdvancements playerAdvancementsIn, ICriterionTrigger.Listener<Instance> listener) {
    }

    @Override
    public void removeAllListeners(PlayerAdvancements playerAdvancementsIn) {
    }

    @Override
    public Instance deserializeInstance(com.google.gson.JsonObject json, com.google.gson.JsonDeserializationContext context) {
        // 1.12 refuses a file naming an unknown recipe; here the recipes may load after it, so the instance then has no recipe
        var name = json != null && json.has("recipe") ? legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(json, "recipe") : null;
        return new Instance(name == null ? null : legacyconnector.v1_12_2.net.minecraft.item.crafting.CraftingManager.getRecipe(new ResourceLocation(name)),
                json);
    }

    public void trigger(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player, legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe recipe) {
        var sp = player == null ? null : player.mcc$serverPlayer();
        if (sp == null) return;
        if (recipe == null || recipe.getRegistryName() == null) return;
        var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeViews1122.holder(sp.server.getRecipeManager(), recipe);
        if (modern != null) net.minecraft.advancements.CriteriaTriggers.RECIPE_UNLOCKED.trigger(sp, modern);
    }

    public static class Instance extends AbstractCriterionInstance {
        private final legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe recipe;

        public Instance() {
            this(null, null);
        }

        /** An instance read from the given conditions JSON (not a 1.12 constructor). */
        Instance(legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe recipe, com.google.gson.JsonObject conditions) {
            super(ID);
            this.recipe = recipe;
            mcc$with(conditions);
        }

        /** 1.12's constructor (its conditions, kept as their 1.12 JSON). */
        public Instance(legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe recipe) {
            super(ID);
            this.recipe = recipe;
            mcc$with(org.kylebeep.legacyconnector.v1_12_2.advancement.LegacyJson1122.obj("recipe", recipe));
        }

        /** Whether this is the recipe that was unlocked (the same object, as in 1.12). */
        public boolean test(legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe recipeIn) {
            return recipe == recipeIn;
        }
    }
}
