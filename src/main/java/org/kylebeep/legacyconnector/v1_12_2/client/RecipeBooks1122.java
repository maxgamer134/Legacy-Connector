package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_12_2.net.minecraft.client.gui.recipebook.IRecipeShownListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeViews1122;

/** What the server says about recipes, told to a mod's own screen with a recipe book as 1.12.2's {@code NetHandlerPlayClient} told it. */
public final class RecipeBooks1122 {
    private RecipeBooks1122() {}

    /** Recipes were learned or forgotten. */
    public static void changed(Screen screen) {
        var book = own(screen);
        if (book != null) book.recipesUpdated();
    }

    /** A recipe of the open window could not be laid out for lack of something. */
    public static void ghost(Screen screen, RecipeHolder<?> recipe) {
        var book = own(screen);
        if (book == null || !(book instanceof GuiContainer window)) return;
        var panel = book.func_194310_f();
        var legacy = panel == null ? null : RecipeViews1122.legacy(recipe);
        if (legacy != null) panel.setupGhostRecipe(legacy, window.inventorySlots.inventorySlots);
    }

    /** The mod's screen, if it has a book; the game's own screens are told by the game. */
    static IRecipeShownListener own(Screen screen) {
        if (screen == null || screen instanceof RecipeUpdateListener) return null;
        GuiScreen legacy = ScreenEvents1122.legacyOf(screen);
        return legacy instanceof IRecipeShownListener book ? book : null;
    }
}
