package org.kylebeep.legacyconnector.v1_12_2.adapter;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.RecipesArmorDyes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/**
 * Dyeing a mod's leather armour: 1.12.2's recipe took every {@code ItemArmor} of the leather material and asked it {@code hasColor}, {@code getColor} and
 * {@code setColor}. The modern recipe takes the items of a tag and keeps the colour itself, so a mod's piece has the old recipe; the game's own has the modern.
 */
public final class ArmorDye1122 extends CustomRecipe {
    private static final RecipesArmorDyes ORIGINAL = new RecipesArmorDyes();

    public ArmorDye1122(CraftingBookCategory category) {
        super(category);
    }

    private static boolean dyeable(net.minecraft.world.item.Item item) {
        return item instanceof Legacy1122Item hosted && hosted.legacy() instanceof ItemArmor armor && armor.getArmorMaterial() == ItemArmor.ArmorMaterial.LEATHER;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        boolean own = false;
        for (int i = 0; i < input.size() && !own; i++) own = dyeable(input.getItem(i).getItem());
        if (!own) return false;
        return ORIGINAL.matches(LegacyRecipes1122.grid(input, 0, 0), null);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        try {
            return Stacks1122.toModern(ORIGINAL.getCraftingResult(LegacyRecipes1122.grid(input, 0, 0))).copy();
        } catch (RuntimeException | LinkageError e) { // the mod's own colour code
            LegacyRecipes1122.failed("(dyeing armour)", e);
            return ItemStack.EMPTY;
        }
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return LegacyRecipes1122.ARMOR_DYE.get();
    }

    /** The recipe, when a mod has such armour. */
    public static void contribute(Map<String, Supplier<byte[]>> out) {
        for (var item : BuiltInRegistries.ITEM) {
            if (!dyeable(item)) continue;
            byte[] json = "{\"type\":\"legacyconnector:armor_dye_1122\",\"category\":\"misc\"}".getBytes(StandardCharsets.UTF_8);
            out.put("data/legacyconnector/recipe/armor_dye_1122.json", () -> json);
            return;
        }
    }
}
