package org.kylebeep.legacyconnector.v1_20_1.compat.create;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.fluids.potion.PotionFluid.BottleType;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.DataComponentFluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ApiCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OldFluidData1201;

/**
 * Create 0.5's {@code FluidIngredient} for addons built against it: Create 6 has none and takes NeoForge's {@code SizedFluidIngredient}, which an
 * addon's references become ({@code lib-classes.tsv}); these are the old methods ({@code lib-calls.tsv}).
 */
public final class FluidIngredients1201 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Recipes");

    private FluidIngredients1201() {}

    /** The {@code nbt} of a recipe's fluid or item, an object or a string. One that does not parse was reported and left out. */
    public static CompoundTag nbt(JsonObject json) {
        if (!json.has("nbt")) return null;
        JsonElement e = json.get("nbt");
        try {
            return TagParser.parseTag(e.isJsonObject() ? e.toString() : GsonHelper.convertToString(e, "nbt"));
        } catch (CommandSyntaxException ex) {
            LOG.warn("The nbt of a recipe could not be read: {}", ex.getMessage());
            return null;
        }
    }

    /** A fluid with the data 1.20.1 kept in its tag. Create's potion has components of its own for it, any other fluid keeps the tag as custom data. */
    public static FluidStack stack(Fluid fluid, int amount, CompoundTag tag) {
        FluidStack stack = ApiCompat.newFluidStack(fluid, amount);
        if (tag == null || tag.isEmpty() || stack.isEmpty()) return stack;
        ResourceLocation id = BuiltInRegistries.FLUID.getKey(fluid);
        if (id.getNamespace().equals("create") && (id.getPath().equals("potion") || id.getPath().equals("flowing_potion"))) return potion(stack, tag);
        return ApiCompat.fluidWithTag(fluid, amount, tag);
    }

    /** The keys of a potion item ({@code Potion}, {@code CustomPotionEffects}) and {@code Bottle}, the kind of bottle it came from. */
    static FluidStack potion(FluidStack stack, CompoundTag tag) {
        CompoundTag rest = tag.copy();
        String bottle = rest.getString("Bottle");
        rest.remove("Bottle");
        ItemStack item = new ItemStack(Items.POTION);
        DataComponentPatch before = item.getComponentsPatch();
        if (!rest.isEmpty()) ItemStackNbt.setTag(item, rest);
        if (!item.getComponentsPatch().equals(before)) stack.applyComponents(item.getComponentsPatch());
        if (!bottle.isEmpty()) {
            // a name it did not know was its first
            BottleType type = BottleType.REGULAR;
            for (BottleType b : BottleType.values()) if (b.name().equals(bottle)) type = b;
            stack.set(AllDataComponents.POTION_FLUID_BOTTLE_TYPE, type);
        }
        return stack;
    }

    public static SizedFluidIngredient fromFluid(Fluid fluid, int amount) {
        return SizedFluidIngredient.of(fluid, amount);
    }

    public static SizedFluidIngredient fromTag(TagKey<Fluid> tag, int amount) {
        return SizedFluidIngredient.of(tag, amount);
    }

    public static List<FluidStack> getMatchingFluidStacks(SizedFluidIngredient ingredient) {
        return Arrays.asList(ingredient.getFluids());
    }

    /**
     * Reads Create 0.5's {@code {"fluid"|"fluidTag", "amount"}}, which it wrote without a type, and the typed form the data converter writes. A fluid with
     * {@code nbt} is only met by one that has this data; it may have more beside it ({@link OldFluidData1201}).
     */
    public static SizedFluidIngredient deserialize(JsonElement json) {
        JsonObject o = json.getAsJsonObject();
        if (!o.has("type")) {
            JsonObject typed = new JsonObject();
            boolean single = o.has("fluid");
            CompoundTag tag = single ? nbt(o) : null;
            if (tag != null && !tag.isEmpty()) {
                ResourceLocation name = ResourceLocation.parse(GsonHelper.getAsString(o, "fluid"));
                Fluid fluid = BuiltInRegistries.FLUID.getOptional(name).orElseThrow(() -> new JsonSyntaxException("Unknown fluid '" + name + "'"));
                int amount = GsonHelper.getAsInt(o, "amount", 1000);
                FluidStack stack = stack(fluid, amount, tag);
                if (stack.isEmpty()) throw new JsonSyntaxException("Invalid empty fluid '" + name + "'");
                return new SizedFluidIngredient(DataComponentFluidIngredient.of(false, stack), amount);
            }
            typed.addProperty("type", single ? "neoforge:single" : "neoforge:tag");
            typed.addProperty("amount", o.has("amount") ? o.get("amount").getAsInt() : 1000);
            typed.add(single ? "fluid" : "tag", o.get(single ? "fluid" : "fluidTag"));
            o = typed;
        }
        return SizedFluidIngredient.FLAT_CODEC.parse(ops(), o).getOrThrow(com.google.gson.JsonSyntaxException::new);
    }

    /** With the registries: a set of fluids is written as one name or a list, and only then both are read. */
    private static RegistryOps<JsonElement> ops() {
        return RegistryOps.create(JsonOps.INSTANCE, MigrateContext.registries());
    }

    public static JsonObject serialize(SizedFluidIngredient ingredient) {
        JsonObject json = SizedFluidIngredient.FLAT_CODEC.encodeStart(ops(), ingredient).getOrThrow(IllegalStateException::new).getAsJsonObject();
        keepNumberKinds(json, customData(ingredient));
        return json;
    }

    /** The custom data an ingredient asks for, or null. */
    public static CustomData customData(SizedFluidIngredient ingredient) {
        if (!(ingredient.ingredient() instanceof DataComponentFluidIngredient data)) return null;
        var asked = data.components().asPatch().get(DataComponents.CUSTOM_DATA);
        return asked == null ? null : asked.orElse(null);
    }

    /**
     * Writes the custom data of a stack or ingredient as text, which its reader takes as well. As a JSON object a number loses its kind: an int 3 comes back as
     * a byte, and is then not the 3 a recipe asks for.
     */
    public static void keepNumberKinds(JsonElement written, CustomData data) {
        if (data == null || !written.isJsonObject() || !(written.getAsJsonObject().get("components") instanceof JsonObject components)) return;
        if (components.has("minecraft:custom_data")) components.addProperty("minecraft:custom_data", data.copyTag().toString());
    }

    public static SizedFluidIngredient read(FriendlyByteBuf buffer) {
        return SizedFluidIngredient.STREAM_CODEC.decode(registry(buffer));
    }

    public static void write(SizedFluidIngredient ingredient, FriendlyByteBuf buffer) {
        SizedFluidIngredient.STREAM_CODEC.encode(registry(buffer), ingredient);
    }

    private static RegistryFriendlyByteBuf registry(FriendlyByteBuf buffer) {
        return buffer instanceof RegistryFriendlyByteBuf r ? r
                : new RegistryFriendlyByteBuf(buffer, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
    }
}
