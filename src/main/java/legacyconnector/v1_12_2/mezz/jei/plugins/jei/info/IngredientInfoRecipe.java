package legacyconnector.v1_12_2.mezz.jei.plugins.jei.info;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.mezz.jei.api.IGuiHelper;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IIngredientType;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.util.Translator;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;

/** JEI 4's (1.12.2) information page: the ingredients it is about and a part of the text. */
public class IngredientInfoRecipe<T> implements IRecipeWrapper {
    private static final int LINE_SPACING = 2, WIDTH = 160, TEXT_HEIGHT = 105;

    private final List<String> description;
    private final List<T> ingredients;
    private final IIngredientType<T> ingredientType;
    private final IDrawable slotDrawable;

    /** The text of the translation keys on as many pages as it takes: broken where the translations say {@code \\n} and at the page's width. */
    public static <T> List<IngredientInfoRecipe<T>> create(IGuiHelper guiHelper, List<T> ingredients, IIngredientType<T> ingredientType, String... descriptionKeys) {
        // none before the game has one, and then nothing is measured
        var font = net.minecraft.client.Minecraft.getInstance() == null ? null : Minecraft.getMinecraft().fontRenderer;
        List<String> lines = new ArrayList<>();
        for (String key : descriptionKeys) {
            for (String line : Translator.translateToLocal(key).split("\\\\n")) {
                if (font == null) lines.add(line);
                else lines.addAll(font.listFormattedStringToWidth(line, WIDTH));
            }
        }
        int perPage = TEXT_HEIGHT / ((font == null ? 9 : font.FONT_HEIGHT) + LINE_SPACING);
        List<IngredientInfoRecipe<T>> pages = new ArrayList<>();
        for (int from = 0; from < lines.size(); from += perPage) {
            pages.add(new IngredientInfoRecipe<>(guiHelper, ingredients, ingredientType, lines.subList(from, Math.min(from + perPage, lines.size()))));
        }
        return pages;
    }

    private IngredientInfoRecipe(IGuiHelper guiHelper, List<T> ingredients, IIngredientType<T> ingredientType, List<String> description) {
        this.description = description;
        this.ingredients = ingredients;
        this.ingredientType = ingredientType;
        this.slotDrawable = guiHelper.getSlotDrawable();
    }

    @Override
    public void getIngredients(IIngredients ingredients) {
        ingredients.setInputLists(ingredientType, List.of(this.ingredients));
        ingredients.setOutputs(ingredientType, this.ingredients);
    }

    @Override
    public void drawInfo(Minecraft minecraft, int recipeWidth, int recipeHeight, int mouseX, int mouseY) {
        int y = slotDrawable.getHeight() + 4;
        for (String line : description) {
            minecraft.fontRenderer.drawString(line, 0, y, java.awt.Color.black.getRGB());
            y += minecraft.fontRenderer.FONT_HEIGHT + LINE_SPACING;
        }
    }

    public List<String> getDescription() {
        return description;
    }
}
