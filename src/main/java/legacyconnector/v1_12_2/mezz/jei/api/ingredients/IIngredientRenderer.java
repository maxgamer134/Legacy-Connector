package legacyconnector.v1_12_2.mezz.jei.api.ingredients;

/** JEI 4 API: draws an ingredient of a mod's own type (recorded; slots of such types are not shown by the modern JEI). Legacy plugins run on the modern JEI through org.kylebeep.legacyconnector.compat.jei.Jei1122Bridge. */
public interface IIngredientRenderer<T> {
    void render(legacyconnector.v1_12_2.net.minecraft.client.Minecraft minecraft, int xPosition, int yPosition, T ingredient);
    /** A renderer of JEI before 4.12 (Minecraft 1.9 to 1.11) only has the form without the flag. */
    default java.util.List<String> getTooltip(legacyconnector.v1_12_2.net.minecraft.client.Minecraft minecraft, T ingredient, legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag tooltipFlag) {
        return getTooltip(minecraft, ingredient);
    }

    default java.util.List<String> getTooltip(legacyconnector.v1_12_2.net.minecraft.client.Minecraft minecraft, T ingredient) {
        return new java.util.ArrayList<>();
    }
    default legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer getFontRenderer(legacyconnector.v1_12_2.net.minecraft.client.Minecraft minecraft, T ingredient) {
        return minecraft.fontRenderer;
    }
}
