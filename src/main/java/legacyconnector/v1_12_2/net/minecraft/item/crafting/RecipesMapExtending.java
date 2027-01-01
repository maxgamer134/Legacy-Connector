package legacyconnector.v1_12_2.net.minecraft.item.crafting;

import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.storage.MapData;
import legacyconnector.v1_12_2.net.minecraft.world.storage.MapDecoration;

/** 1.12.2's dynamic map extending: a filled map with paper all around shows twice the width, up to scale 4; explorers' maps do not. */
public class RecipesMapExtending extends ShapedRecipes {
    public RecipesMapExtending() {
        super("", 3, 3, mcc$cells(), new ItemStack(Items.MAP));
    }

    private static NonNullList<Ingredient> mcc$cells() {
        NonNullList<Ingredient> cells = NonNullList.withSize(9, Ingredient.EMPTY);
        for (int i = 0; i < 9; ++i) cells.set(i, i == 4 ? Ingredient.fromItem(Items.FILLED_MAP) : Ingredient.fromItems(Items.PAPER));
        return cells;
    }

    private static ItemStack mcc$map(InventoryCrafting inv) {
        for (int i = 0; i < inv.getSizeInventory(); ++i) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.getItem() == Items.FILLED_MAP) return stack;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean matches(InventoryCrafting inv, World worldIn) {
        if (!super.matches(inv, worldIn)) return false;
        ItemStack map = mcc$map(inv);
        if (map.isEmpty()) return false;
        MapData data = Items.FILLED_MAP.getMapData(map, worldIn);
        return data != null && !isExplorationMap(data) && MapData.mcc$get$scale(data) < 4;
    }

    private boolean isExplorationMap(MapData data) {
        if (data.mapDecorations == null) return false;
        for (MapDecoration decoration : data.mapDecorations.values()) {
            if (decoration.getType() == MapDecoration.Type.MANSION || decoration.getType() == MapDecoration.Type.MONUMENT) return true;
        }
        return false;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        ItemStack result = mcc$map(inv).copy();
        result.setCount(1);
        if (result.getTagCompound() == null) result.setTagCompound(new NBTTagCompound());
        result.getTagCompound().setInteger("map_scale_direction", 1);
        return result;
    }

    @Override
    public boolean isDynamic() {
        return true;
    }
}
