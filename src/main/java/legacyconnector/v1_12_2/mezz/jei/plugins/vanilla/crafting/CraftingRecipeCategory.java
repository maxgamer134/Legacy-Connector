package legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.crafting;

import java.util.List;
import legacyconnector.v1_12_2.mezz.jei.api.IGuiHelper;
import legacyconnector.v1_12_2.mezz.jei.api.gui.ICraftingGridHelper;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.VanillaTypes;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.wrapper.ICraftingRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.wrapper.ICustomCraftingRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.wrapper.IShapedCraftingRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.config.Constants;
import legacyconnector.v1_12_2.mezz.jei.startup.ForgeModIdHelper;
import legacyconnector.v1_12_2.mezz.jei.util.Translator;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting;

/** JEI 4's (1.12.2) crafting category: slot 0 is the result, 1 to 9 the grid. */
public class CraftingRecipeCategory implements IRecipeCategory<IRecipeWrapper> {
    private static final int OUTPUT = 0, FIRST_INPUT = 1;
    public static final int width = 116;
    public static final int height = 54;

    private final IDrawable background;
    private final IDrawable icon;
    private final String localizedName;
    private final ICraftingGridHelper craftingGridHelper;

    public CraftingRecipeCategory(IGuiHelper guiHelper) {
        this.background = guiHelper.createDrawable(Constants.RECIPE_GUI_VANILLA, 0, 60, width, height);
        this.icon = guiHelper.createDrawableIngredient(new ItemStack(Blocks.CRAFTING_TABLE));
        this.localizedName = Translator.translateToLocal("gui.jei.category.craftingTable");
        this.craftingGridHelper = guiHelper.createCraftingGridHelper(FIRST_INPUT, OUTPUT);
    }

    @Override public String getUid() { return VanillaRecipeCategoryUid.CRAFTING; }
    @Override public String getTitle() { return localizedName; }
    @Override public String getModName() { return "Minecraft"; }
    @Override public IDrawable getBackground() { return background; }
    @Override public IDrawable getIcon() { return icon; }

    @Override
    public void setRecipe(IRecipeLayout recipeLayout, IRecipeWrapper recipeWrapper, IIngredients ingredients) {
        var stacks = recipeLayout.getItemStacks();
        stacks.init(OUTPUT, false, 94, 18);
        for (int i = 0; i < 9; i++) stacks.init(FIRST_INPUT + i, true, i % 3 * 18, i / 3 * 18);
        if (recipeWrapper instanceof ICustomCraftingRecipeWrapper custom) {
            custom.setRecipe(recipeLayout, ingredients);
            return;
        }
        List<List<ItemStack>> inputs = ingredients.getInputs(VanillaTypes.ITEM);
        if (recipeWrapper instanceof IShapedCraftingRecipeWrapper shaped) {
            craftingGridHelper.setInputs(stacks, inputs, shaped.getWidth(), shaped.getHeight());
        } else {
            craftingGridHelper.setInputs(stacks, inputs);
            recipeLayout.setShapeless();
        }
        stacks.set(OUTPUT, ingredients.getOutputs(VanillaTypes.ITEM).get(0));
        ResourceLocation name = recipeWrapper instanceof ICraftingRecipeWrapper crafting ? crafting.getRegistryName() : null;
        if (name != null) stacks.addTooltipCallback((slot, input, ingredient, tooltip) -> {
            if (slot == OUTPUT) describe(name, ingredient, tooltip);
        });
    }

    /** The mod of a recipe that makes another mod's item, and with advanced tooltips the recipe's name. */
    private static void describe(ResourceLocation recipe, ItemStack made, List<String> tooltip) {
        ResourceLocation item = made.getItem().getRegistryName();
        if (item != null && !recipe.getResourceDomain().equals(item.getResourceDomain())) {
            String mod = ForgeModIdHelper.getInstance().getFormattedModNameForModId(recipe.getResourceDomain());
            if (mod != null) tooltip.add(TextFormatting.GRAY + Translator.translateToLocalFormatted("jei.tooltip.recipe.by", mod));
        }
        if (GameSettings.mcc$get$advancedItemTooltips(Minecraft.mcc$get$gameSettings(Minecraft.getMinecraft())) || GuiScreen.isShiftKeyDown()) {
            tooltip.add(TextFormatting.DARK_GRAY + Translator.translateToLocalFormatted("jei.tooltip.recipe.id", recipe.toString()));
        }
    }
}
