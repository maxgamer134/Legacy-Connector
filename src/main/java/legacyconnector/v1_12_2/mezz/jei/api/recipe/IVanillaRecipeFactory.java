package legacyconnector.v1_12_2.mezz.jei.api.recipe;

/** JEI 4 API: wrappers for vanilla categories (anvil, brewing) a plugin adds recipes to. Legacy plugins run on the modern JEI through org.kylebeep.legacyconnector.compat.jei.Jei1122Bridge. */
public interface IVanillaRecipeFactory {
    IRecipeWrapper createAnvilRecipe(legacyconnector.v1_12_2.net.minecraft.item.ItemStack leftInput, java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> rightInputs, java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> outputs);
    IRecipeWrapper createBrewingRecipe(java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> ingredients, legacyconnector.v1_12_2.net.minecraft.item.ItemStack potionInput, legacyconnector.v1_12_2.net.minecraft.item.ItemStack potionOutput);

    IRecipeWrapper createAnvilRecipe(java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> leftInputs, java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> rightInputs, java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> outputs);

    IRecipeWrapper createSmeltingRecipe(java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> inputs, legacyconnector.v1_12_2.net.minecraft.item.ItemStack output);
}
