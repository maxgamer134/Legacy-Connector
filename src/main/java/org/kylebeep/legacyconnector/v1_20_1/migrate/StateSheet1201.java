package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.StateSwitchingButton;
import net.minecraft.resources.Identifier;

/**
 * The picture of a 1.20.1 {@code StateSwitchingButton}: a region of a texture, moved by {@code xDiff} when the button is on and by {@code yDiff} under the
 * mouse. 1.21.1's button has four sprites instead and lost the fields; a translated mod's button (a recipe book's filter, page and tab buttons) keeps its
 * region here ({@code StateSwitchingButtonSheet1201Mixin} holds it and draws it), and subclasses that draw themselves read the old fields from it.
 */
public record StateSheet1201(Identifier texture, int x, int y, int xDiff, int yDiff) {
    /** The game's own sheet lost all regions but the book itself to sprites; this one has them back at their places ({@code LegacySplitSheets}). */
    private static final Identifier BOOK = Identifier.withDefaultNamespace("textures/gui/recipe_book.png");
    static final Identifier WHOLE_BOOK = Identifier.withDefaultNamespace("textures/gui/legacy_recipe_book.png");
    /** The fields of a button no texture was given yet. */
    private static final StateSheet1201 NONE = new StateSheet1201(null, 0, 0, 0, 0);

    /** A button that can hold one (every {@code StateSwitchingButton}, by mixin). */
    public interface Slot {
        StateSheet1201 legacyconnector$sheet();

        void legacyconnector$setSheet(StateSheet1201 sheet);
    }

    private static StateSheet1201 of(StateSwitchingButton button) {
        StateSheet1201 sheet = (Object) button instanceof Slot slot ? slot.legacyconnector$sheet() : null;
        return sheet == null ? NONE : sheet;
    }

    private static void set(StateSwitchingButton button, StateSheet1201 sheet) {
        if ((Object) button instanceof Slot slot) slot.legacyconnector$setSheet(sheet);
    }

    /** {@code button.initTextureValues(x, y, xDiff, yDiff, texture)}. */
    public static void init(StateSwitchingButton button, int x, int y, int xDiff, int yDiff, Identifier texture) {
        set(button, new StateSheet1201(whole(texture), x, y, xDiff, yDiff));
    }

    /** The texture with all regions 1.20.1's had: the recipe book's put together again, any other as it is. Also {@code RecipeBookComponent.RECIPE_BOOK_LOCATION}. */
    public static Identifier whole(Identifier texture) {
        return BOOK.equals(texture) ? WHOLE_BOOK : texture;
    }

    /** 1.20.1's {@code renderWidget}: false when the button has no texture (nothing drawn). */
    public boolean draw(GuiGraphicsExtractor graphics, StateSwitchingButton button) {
        if (texture == null) return false;
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        graphics.blit(texture, button.getX(), button.getY(), u(button.isStateTriggered()), v(button.isHoveredOrFocused()), button.getWidth(), button.getHeight());
        com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        return true;
    }

    int u(boolean on) {
        return on ? x + xDiff : x;
    }

    int v(boolean hovered) {
        return hovered ? y + yDiff : y;
    }

    // ---- the protected fields, read and written by subclasses

    public static Identifier getTexture(StateSwitchingButton button) {
        return of(button).texture;
    }

    public static int getX(StateSwitchingButton button) {
        return of(button).x;
    }

    public static int getY(StateSwitchingButton button) {
        return of(button).y;
    }

    public static int getXDiff(StateSwitchingButton button) {
        return of(button).xDiff;
    }

    public static int getYDiff(StateSwitchingButton button) {
        return of(button).yDiff;
    }

    public static void setTexture(StateSwitchingButton button, Identifier texture) {
        StateSheet1201 s = of(button);
        set(button, new StateSheet1201(whole(texture), s.x, s.y, s.xDiff, s.yDiff));
    }

    public static void setX(StateSwitchingButton button, int x) {
        StateSheet1201 s = of(button);
        set(button, new StateSheet1201(s.texture, x, s.y, s.xDiff, s.yDiff));
    }

    public static void setY(StateSwitchingButton button, int y) {
        StateSheet1201 s = of(button);
        set(button, new StateSheet1201(s.texture, s.x, y, s.xDiff, s.yDiff));
    }

    public static void setXDiff(StateSwitchingButton button, int xDiff) {
        StateSheet1201 s = of(button);
        set(button, new StateSheet1201(s.texture, s.x, s.y, xDiff, s.yDiff));
    }

    public static void setYDiff(StateSwitchingButton button, int yDiff) {
        StateSheet1201 s = of(button);
        set(button, new StateSheet1201(s.texture, s.x, s.y, s.xDiff, yDiff));
    }
}
