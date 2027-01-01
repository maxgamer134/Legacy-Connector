package org.kylebeep.legacyconnector.core.recipe;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BridgeHelpers;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CutGrid1201;

/** What the game's {@code ofPositioned} gives with the layer's mixin in it (unit tests run without mixins). */
public final class PlacedInput extends CraftingInput implements CutGrid1201 {
    private int width, height, left, top;
    private BridgeHelpers.GridContainer shown;

    private PlacedInput(CraftingInput.Positioned of, int width, int height) {
        super(of.input().width(), of.input().height(), of.input().items());
        legacyconnector$cutFrom(width, height, of.left(), of.top());
    }

    /** A grid with the items at these slots: {@code slot, item, slot, item...}. */
    public static PlacedInput of(int width, int height, Object... slotAndItem) {
        List<ItemStack> items = new ArrayList<>(NonNullList.withSize(width * height, ItemStack.EMPTY));
        for (int i = 0; i < slotAndItem.length; i += 2) items.set((Integer) slotAndItem[i], slotAndItem[i + 1] instanceof ItemStack stack ? stack : new ItemStack((Item) slotAndItem[i + 1]));
        return new PlacedInput(CraftingInput.ofPositioned(width, height, items), width, height);
    }

    @Override
    public int legacyconnector$gridWidth() {
        return width;
    }

    @Override
    public int legacyconnector$gridHeight() {
        return height;
    }

    @Override
    public int legacyconnector$left() {
        return left;
    }

    @Override
    public int legacyconnector$top() {
        return top;
    }

    @Override
    public void legacyconnector$cutFrom(int width, int height, int left, int top) {
        this.width = width;
        this.height = height;
        this.left = left;
        this.top = top;
    }

    @Override
    public BridgeHelpers.GridContainer legacyconnector$shown() {
        return shown;
    }

    @Override
    public void legacyconnector$shown(BridgeHelpers.GridContainer container) {
        shown = container;
    }
}
