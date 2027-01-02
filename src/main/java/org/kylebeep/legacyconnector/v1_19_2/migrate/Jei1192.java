package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableAnimated;
import mezz.jei.api.gui.drawable.IDrawableStatic;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.ITypedIngredient;

/**
 * Forge 36 to 43 recipe viewer calls: JEI up to 11 drew with a {@code PoseStack}, today's with a {@code GuiGraphics}
 * ({@code forward/1.19.2/lib-calls.tsv}). The mod's own overrides of the old shapes are reached through {@code lib-bridges.tsv}.
 */
public final class Jei1192 {
    private Jei1192() {}

    public static void draw(IDrawable drawable, PoseStack pose, int x, int y) {
        drawable.draw(Gui1192.graphics(pose), x, y);
    }

    public static void draw(IDrawable drawable, PoseStack pose) {
        drawable.draw(Gui1192.graphics(pose));
    }

    public static void draw(IDrawableAnimated drawable, PoseStack pose, int x, int y) {
        drawable.draw(Gui1192.graphics(pose), x, y);
    }

    public static void draw(IDrawableAnimated drawable, PoseStack pose) {
        drawable.draw(Gui1192.graphics(pose));
    }

    public static void draw(IDrawableStatic drawable, PoseStack pose, int x, int y) {
        drawable.draw(Gui1192.graphics(pose), x, y);
    }

    public static void draw(IDrawableStatic drawable, PoseStack pose) {
        drawable.draw(Gui1192.graphics(pose));
    }

    /** {@code IDrawableStatic.draw(pose, x, y, maskTop, maskBottom, maskLeft, maskRight)}. */
    public static void draw(IDrawableStatic drawable, PoseStack pose, int x, int y, int maskTop, int maskBottom, int maskLeft, int maskRight) {
        drawable.draw(Gui1192.graphics(pose), x, y, maskTop, maskBottom, maskLeft, maskRight);
    }

    public static void drawHighlight(IRecipeSlotView slot, PoseStack pose, int color) {
        slot.drawHighlight(Gui1192.graphics(pose), color);
    }

    public static void drawHighlight(IRecipeSlotDrawable slot, PoseStack pose, int color) {
        slot.drawHighlight(Gui1192.graphics(pose), color);
    }

    public static <T> void render(IIngredientRenderer<T> renderer, PoseStack pose, T ingredient) {
        renderer.render(Gui1192.graphics(pose), ingredient);
    }

    /** Bridge argument: a ghost ingredient handler of JEI 9 and older is asked with the ingredient itself, not the typed one. */
    public static Object ingredient(ITypedIngredient<?> typed) {
        return typed.getIngredient();
    }

    // JEI 5 to 7 (1.14 to 1.16) drew with no stack at all
    public static void draw(IDrawable drawable, int x, int y) {
        drawable.draw(Gui1192.frameGraphics(), x, y);
    }

    public static void draw(IDrawable drawable) {
        drawable.draw(Gui1192.frameGraphics());
    }

    public static void draw(IDrawableAnimated drawable, int x, int y) {
        drawable.draw(Gui1192.frameGraphics(), x, y);
    }

    public static void draw(IDrawableAnimated drawable) {
        drawable.draw(Gui1192.frameGraphics());
    }

    public static void draw(IDrawableStatic drawable, int x, int y) {
        drawable.draw(Gui1192.frameGraphics(), x, y);
    }

    public static void draw(IDrawableStatic drawable) {
        drawable.draw(Gui1192.frameGraphics());
    }

    public static void draw(IDrawableStatic drawable, int x, int y, int maskTop, int maskBottom, int maskLeft, int maskRight) {
        drawable.draw(Gui1192.frameGraphics(), x, y, maskTop, maskBottom, maskLeft, maskRight);
    }
}
