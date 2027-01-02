package org.kylebeep.legacyconnector.fabric.v1_20_1;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient;
import net.fabricmc.fabric.api.recipe.v1.ingredient.DefaultCustomIngredients;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;

/** Fabric API's custom ingredients with the 1.20.1 serializers and NBT. */
public final class FabricIngredients {
    private FabricIngredients() {}

    /** {@code getCodec(allowEmpty)} of a mod's serializer; 1.20.1 left the empty check to the serializer. */
    public static MapCodec<CustomIngredient> codec(Object serializer, boolean allowEmpty) {
        LegacyIngredientSerializer s = (LegacyIngredientSerializer) serializer;
        return new JsonMapCodec<>(s::read, ingredient -> {
            JsonObject json = new JsonObject();
            s.write(json, ingredient);
            return json;
        });
    }

    public static StreamCodec<RegistryFriendlyByteBuf, CustomIngredient> packetCodec(Object serializer) {
        LegacyIngredientSerializer s = (LegacyIngredientSerializer) serializer;
        return StreamCodec.of((buf, ingredient) -> s.write(buf, ingredient), s::read);
    }

    /** {@code Ingredient.fromJson} of a Fabric mod: {@link #vanilla} first. */
    public static Ingredient fromJson(JsonElement json) {
        return MiscCompat.ingredientFromJson(vanilla(json));
    }

    public static Ingredient fromJson(JsonElement json, boolean allowEmpty) {
        return MiddleCompat.ingredientFromJson(vanilla(json), allowEmpty);
    }

    /**
     * The game read an ingredient's {@code item} or {@code tag} and ignored a {@code type} beside it (Fabric's own types are {@code fabric:type}), so a
     * mod could write one nothing registers (a Forge recipe carried over: Farmer's Delight's cutting tools). NeoForge takes a {@code type} for a custom
     * ingredient and refuses the recipe. The JSON as the game read it; the mod's own object is not changed.
     */
    public static JsonElement vanilla(JsonElement json) {
        if (json != null && json.isJsonArray()) {
            JsonArray out = new JsonArray();
            json.getAsJsonArray().forEach(e -> out.add(vanilla(e)));
            return out;
        }
        if (json == null || !json.isJsonObject()) return json;
        JsonObject o = json.getAsJsonObject();
        if (!o.has("type") || !o.has("item") && !o.has("tag")) return json;
        JsonObject out = o.deepCopy();
        out.remove("type");
        return out;
    }

    /**
     * {@code DefaultCustomIngredients.nbt(base, nbt, strict)}: the keys that are components now have to be equal, the others contained in the custom data.
     * A strict ingredient therefore also takes a stack with further custom data.
     */
    public static Ingredient nbt(Ingredient base, CompoundTag nbt, boolean strict) {
        if (nbt == null || nbt.isEmpty()) return base;
        ItemStack[] items = base.getItems();
        ItemStack sample = new ItemStack(items.length == 0 || items[0].isEmpty() ? Items.STICK : items[0].getItem());
        ItemStackNbt.setTag(sample, nbt.copy());
        CustomData custom = sample.get(DataComponents.CUSTOM_DATA);
        DataComponentPatch components = sample.getComponentsPatch().forget(type -> type == DataComponents.CUSTOM_DATA);
        Ingredient out = base;
        if (!components.isEmpty()) out = DefaultCustomIngredients.components(out, components);
        if (custom != null && !custom.isEmpty()) out = DefaultCustomIngredients.customData(out, custom.copyTag());
        return out;
    }

    public static Ingredient nbt(ItemStack stack, boolean strict) {
        return nbt(Ingredient.of(stack.getItem()), ItemStackNbt.getTag(stack), strict);
    }
}
