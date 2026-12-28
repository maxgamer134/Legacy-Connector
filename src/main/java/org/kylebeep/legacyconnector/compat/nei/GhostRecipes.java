package org.kylebeep.legacyconnector.compat.nei;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.codechicken.nei.api.DefaultOverlayRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.inventory.Slot;

/**
 * NEI's recipe overlay ({@code API.registerGuiOverlay}): the ingredients of the recipe the player picked, shown faintly in the empty slots they belong in, for
 * as long as the GUI is open. For the GUIs of mods that registered no handler to move the items.
 */
public final class GhostRecipes {
    private static final Map<GuiContainer, DefaultOverlayRenderer> SHOWN = Collections.synchronizedMap(new WeakHashMap<>());

    private GhostRecipes() {}

    public static void show(GuiContainer gui, DefaultOverlayRenderer recipe) {
        SHOWN.put(gui, recipe);
    }

    /** The ingredient whose place is the slot at {@code x, y} of the GUI, or null. */
    static ItemStack at(DefaultOverlayRenderer recipe, int x, int y) {
        for (PositionedStack stack : recipe.ingreds) if (stack.relx == x && stack.rely == y) return stack.item;
        return null;
    }

    public static void draw(GuiGraphicsExtractor graphics, GuiContainer gui, Slot slot) {
        DefaultOverlayRenderer recipe = SHOWN.isEmpty() ? null : SHOWN.get(gui);
        if (recipe == null || slot.hasItem()) return;
        ItemStack ghost = at(recipe, slot.x, slot.y);
        if (ghost == null) return;
        graphics.renderFakeItem(ItemStack.mcc$toModern(ghost), slot.x, slot.y);
        // the colour of a slot over it, as the recipe book fades its ghosts
        graphics.fill(RenderType.guiGhostRecipeOverlay(), slot.x, slot.y, slot.x + 16, slot.y + 16, 0x808B8B8B);
    }
}
