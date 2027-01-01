package org.kylebeep.legacyconnector.v1_7_10.adapter;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.RecipesArmorDyes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Dyeing a mod's leather armour: 1.7.10's recipe took every {@code ItemArmor} of the cloth material and asked it for its colour. The modern recipe takes the
 * items of a tag and keeps the colour itself, so a mod's piece has the old recipe (with 1.7.10's dye colours); the game's own has the modern.
 */
public final class ArmorDye1710 extends CustomRecipe {
    private static final RecipesArmorDyes ORIGINAL = new RecipesArmorDyes();

    public ArmorDye1710(CraftingBookCategory category) {
        super(category);
    }

    private static boolean dyeable(Item item) {
        return item instanceof LegacyItemHolder hosted && hosted.legacyItem() instanceof ItemArmor armor && armor.getArmorMaterial() == ItemArmor.ArmorMaterial.CLOTH;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        boolean own = false;
        for (int i = 0; i < input.size() && !own; i++) own = dyeable(input.getItem(i).getItem());
        return own && ORIGINAL.matches(LegacyCraftingRecipe.view(input), null);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        try {
            var out = ORIGINAL.getCraftingResult(LegacyCraftingRecipe.view(input));
            return out == null ? ItemStack.EMPTY : legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(out);
        } catch (RuntimeException | LinkageError e) { // the mod's own colour code
            LegacyCraftingRecipe.failed(e);
            return ItemStack.EMPTY;
        }
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return LegacyCraftingRecipe.ARMOR_DYE.get();
    }

    /** The recipe, when a mod has such armour. */
    public static void contribute(Map<String, Supplier<byte[]>> out) {
        for (var item : BuiltInRegistries.ITEM) {
            if (!dyeable(item) || true) continue;
            byte[] json = "{\"type\":\"legacyconnector:armor_dye_1710\",\"category\":\"misc\"}".getBytes(StandardCharsets.UTF_8);
            out.put("data/legacyconnector/recipe/armor_dye_1710.json", () -> json);
            return;
        }
    }
}
