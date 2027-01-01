package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import org.kylebeep.legacyconnector.core.ReloadRecipes;

/**
 * A recipe of the game (vanilla's, a data pack's or a modern mod's) as 1.12's recipe registry held it: the registry's lookups by name
 * ({@code CraftingManager.getRecipe}, {@code ForgeRegistries.RECIPES}) find {@code minecraft:ender_eye} as 1.12 did ({@code Registries1122.Reg.find}), and the recipe answers its name, result, ingredients and grid size. Crafting stays the game's own (the crafting
 * table asks the modern recipes), so {@link #matches} is false.
 */
public final class GameRecipe1122 extends IForgeRegistryEntry.Impl<IRecipe> implements IRecipe {
    /** By the recipe's id: the game's holders of one id are equal whatever recipe they hold, so the view's own holder tells whether it is still this one. */
    private static final Map<net.minecraft.resources.ResourceLocation, GameRecipe1122> VIEWS = new ConcurrentHashMap<>();

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onWorldLeft(VIEWS::clear);
    }

    private final RecipeHolder<?> holder;

    private GameRecipe1122(RecipeHolder<?> holder) {
        this.holder = holder;
        setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(holder.id().getNamespace(), holder.id().getPath()));
    }

    /** The view of the game's recipe of this id, or null when there is none. One view per recipe of a reload. */
    static IRecipe byName(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name) {
        if (name == null) return null;
        RecipeManager manager = ReloadRecipes.manager();
        var id = net.minecraft.resources.ResourceLocation.tryBuild(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(name.getNamespace()), name.getPath());
        if (manager == null || id == null) return null;
        var holder = manager.byKey(id).orElse(null);
        if (holder == null && "minecraft".equals(name.getNamespace())) {
            String renamed = renamedVanilla(name.getPath());
            var other = renamed == null ? null : net.minecraft.resources.ResourceLocation.tryParse(renamed);
            if (other != null) holder = manager.byKey(other).orElse(null);
        }
        return holder == null ? null : view(holder);
    }

    /** The view of the recipe: the same one each time. */
    static GameRecipe1122 view(RecipeHolder<?> holder) {
        RecipeHolder<?> now = holder;
        return VIEWS.compute(holder.id(), (k, view) -> view != null && view.holder == now ? view : new GameRecipe1122(now));
    }

    /**
     * The modern id of a vanilla 1.12 recipe that 1.21 names otherwise: 1.12 named its recipes after the item they make, so a recipe named after an item
     * 1.21 renamed ({@code speckled_melon}, now {@code glistering_melon_slice}) is the recipe named after the modern item. Null when the name is no
     * renamed vanilla item.
     */
    public static String renamedVanilla(String path) {
        try {
            var item = Registries1122.ITEMS.getValue(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", path));
            var modern = item == null ? null : ItemBridge1122.modern(item, 0);
            if (modern == null) return null;
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(modern);
            return id.getNamespace().equals("minecraft") && !id.getPath().equals(path) ? id.toString() : null;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    public RecipeHolder<?> mcc$holder() {
        return holder;
    }

    @Override
    public boolean matches(InventoryCrafting inv, World worldIn) {
        return false;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        return getRecipeOutput().copy();
    }

    @Override
    public boolean canFit(int width, int height) {
        return holder.value().canCraftInDimensions(width, height);
    }

    @Override
    public ItemStack getRecipeOutput() {
        var registries = ReloadRecipes.registries();
        try {
            return Stacks1122.fromModern(holder.value().getResultItem(registries != null ? registries : net.minecraft.core.RegistryAccess.EMPTY));
        } catch (RuntimeException e) {
            return ItemStack.EMPTY;
        }
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> out = NonNullList.create();
        for (var ingredient : holder.value().getIngredients()) {
            var stacks = ingredient.getItems();
            ItemStack[] legacy = new ItemStack[stacks.length];
            for (int i = 0; i < stacks.length; i++) legacy[i] = Stacks1122.fromModern(stacks[i]);
            out.add(Ingredient.fromStacks(legacy));
        }
        return out;
    }

    @Override
    public boolean isDynamic() {
        return holder.value().isSpecial();
    }

    @Override
    public String getGroup() {
        return holder.value().getGroup();
    }
}
