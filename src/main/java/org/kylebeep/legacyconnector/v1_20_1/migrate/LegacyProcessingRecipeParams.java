package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.ProcessingRecipeParams;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.kylebeep.legacyconnector.v1_20_1.compat.create.FluidIngredients1201;

/**
 * Create 0.5/6.0 (1.20.1) {@code ProcessingRecipeBuilder.ProcessingRecipeParams}: its constructor took the recipe id, which a subclass may read. Create 6
 * (1.21.1) keeps no id in the params; a translated addon class that extends the params class extends this one
 * ({@code Mc1201Migration.swapProcessingRecipeSuper}), which hands the id to the recipe ({@link LegacyProcessingRecipe}).
 */
public class LegacyProcessingRecipeParams extends ProcessingRecipeParams {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Recipes");

    protected ResourceLocation id;
    public boolean keepHeldItem;

    public LegacyProcessingRecipeParams(ResourceLocation id) {
        super();
        this.id = id;
    }

    void read(RegistryFriendlyByteBuf buffer) {
        decode(buffer);
    }

    /** What 1.20.1's {@code ProcessingRecipeSerializer.readFromJson} read; the 1.21.1 names and shapes of the same things are taken as well. */
    static LegacyProcessingRecipeParams fromJson(ResourceLocation id, JsonObject json) {
        LegacyProcessingRecipeParams p = new LegacyProcessingRecipeParams(id);
        for (JsonElement e : GsonHelper.getAsJsonArray(json, "ingredients")) {
            if (isFluidIngredient(e)) {
                if (!e.getAsJsonObject().has("amount")) throw new JsonSyntaxException("Fluid ingredient has to define an amount");
                p.fluidIngredients.add(FluidIngredients1201.deserialize(e));
            } else p.ingredients.add(MiscCompat.ingredientFromJson(e));
        }
        for (JsonElement e : GsonHelper.getAsJsonArray(json, "results")) {
            if (!e.isJsonObject()) throw new JsonSyntaxException("ProcessingOutput must be a json object");
            JsonObject o = e.getAsJsonObject();
            if (o.has("fluid")) p.fluidResults.add(fluid(o));
            else if (o.has("item")) p.results.add(output(o));
            // {"id", "amount"} is a fluid of 1.21.1, {"id", "count"} an item
            else if (o.has("amount")) p.fluidResults.add(parse(FluidStack.CODEC, o));
            else p.results.add(parse(ProcessingOutput.CODEC, o));
        }
        String time = json.has("processingTime") ? "processingTime" : "processing_time";
        if (json.has(time)) p.processingDuration = GsonHelper.getAsInt(json, time);
        String heat = json.has("heatRequirement") ? "heatRequirement" : "heat_requirement";
        if (json.has(heat)) p.requiredHeat = heat(GsonHelper.getAsString(json, heat));
        return p;
    }

    private static <T> T parse(Codec<T> codec, JsonObject json) {
        return codec.parse(RegistryOps.create(JsonOps.INSTANCE, MigrateContext.registries()), json).getOrThrow(JsonSyntaxException::new);
    }

    private static boolean isFluidIngredient(JsonElement e) {
        if (e == null || !e.isJsonObject()) return false;
        JsonObject o = e.getAsJsonObject();
        if (o.has("fluidTag") || o.has("fluid")) return true;
        // Create 1.20.1 wrote "fluid" or "fluidTag" and never a type. The 1.21.1 form names its type (a tag, a fluid with data, several fluids); an
        // ingredient of items may have a type of the same name, but no amount
        if (!o.has("type") || !o.has("amount") || !o.get("type").isJsonPrimitive()) return false;
        ResourceLocation type = ResourceLocation.tryParse(o.get("type").getAsString());
        return type != null && NeoForgeRegistries.FLUID_INGREDIENT_TYPES.containsKey(type);
    }

    private static HeatCondition heat(String name) {
        for (HeatCondition h : HeatCondition.values()) if (h.getSerializedName().equals(name)) return h;
        LOG.warn("Tried to deserialize invalid heat condition: \"{}\"", name);
        return HeatCondition.NONE;
    }

    private static ProcessingOutput output(JsonObject o) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(GsonHelper.getAsString(o, "item"))), GsonHelper.getAsInt(o, "count", 1));
        CompoundTag tag = FluidIngredients1201.nbt(o);
        if (tag != null) ItemStackNbt.setTag(stack, tag);
        return new ProcessingOutput(stack, GsonHelper.getAsFloat(o, "chance", 1));
    }

    private static FluidStack fluid(JsonObject o) {
        ResourceLocation name = ResourceLocation.parse(GsonHelper.getAsString(o, "fluid"));
        Fluid fluid = BuiltInRegistries.FLUID.getOptional(name).orElseThrow(() -> new JsonSyntaxException("Unknown fluid '" + name + "'"));
        if (fluid == Fluids.EMPTY) throw new JsonSyntaxException("Invalid empty fluid '" + name + "'");
        int amount = GsonHelper.getAsInt(o, "amount");
        return FluidIngredients1201.stack(fluid, amount, FluidIngredients1201.nbt(o));
    }
}
