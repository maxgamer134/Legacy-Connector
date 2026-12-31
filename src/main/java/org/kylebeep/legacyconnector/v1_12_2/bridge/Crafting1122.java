package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.IShapedRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.kylebeep.legacyconnector.core.recipe.SameGridRecipes;

/**
 * Legacy crafting grids against the modern recipe book: vanilla's (and modern mods') recipes are data pack recipes that the legacy
 * {@code CraftingManager} registry does not hold, so a legacy container's grid also matches them here.
 */
public final class Crafting1122 {
    private Crafting1122() {}

    private record Match(RecipeHolder<CraftingRecipe> recipe, CraftingInput.Positioned input) {}

    private static Optional<Match> find(InventoryCrafting inv, World world) {
        var level = Inventories1122.level(world);
        if (level == null || inv == null) return Optional.empty();
        List<net.minecraft.world.item.ItemStack> items = new ArrayList<>(inv.getSizeInventory());
        for (int i = 0; i < inv.getSizeInventory(); i++) items.add(Stacks1122.toModern(inv.getStackInSlot(i)));
        int w = inv.getWidth(), h = inv.getHeight();
        if (w * h != items.size()) return Optional.empty();
        var positioned = CraftingInput.ofPositioned(w, h, items);
        var found = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, positioned.input(), level);
        if (found.isPresent() && !answers(found.get())) {
            found = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, positioned.input(), level).stream().filter(Crafting1122::answers).findFirst();
        }
        return found.map(r -> new Match(r, positioned));
    }

    /** Not one a mod took out of the registry since the data packs were loaded, which is in the game's manager until they load again, and no {@link #onlyTrimmed} copy. */
    private static boolean answers(RecipeHolder<CraftingRecipe> recipe) {
        return RecipeBridge1122.answers(recipe.id()) && !onlyTrimmed(recipe);
    }

    /** The answers of {@link #onlyTrimmed}; a data pack load makes new recipes. */
    private static final Map<CraftingRecipe, Boolean> TRIMMED = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Whether the modern recipe is the copy of a registered one that has an empty row or column at its edge. The present game cuts that off, so the copy
     * takes grids the mod's recipe, which is asked for itself, refuses for their place.
     */
    private static boolean onlyTrimmed(RecipeHolder<CraftingRecipe> holder) {
        if (!(holder.value() instanceof ShapedRecipe copy)) return false;
        Boolean known = TRIMMED.get(copy);
        if (known == null) {
            known = false;
            for (var recipe : Registries1122.RECIPES.getValues()) {
                if (!(recipe instanceof IShapedRecipe shaped) || recipe.getRegistryName() == null || !SameGridRecipes.ids1122(recipe.getRegistryName()).contains(holder.id())) continue;
                known = (copy.getWidth() < shaped.getRecipeWidth() || copy.getHeight() < shaped.getRecipeHeight()) && emptyEdge(shaped);
                break;
            }
            TRIMMED.put(copy, known);
        }
        return known;
    }

    private static boolean emptyEdge(IShapedRecipe recipe) {
        int width = recipe.getRecipeWidth(), height = recipe.getRecipeHeight();
        var cells = recipe.getIngredients();
        if (width <= 0 || height <= 0 || cells.size() < width * height) return false;
        boolean top = true, bottom = true, left = true, right = true;
        for (int x = 0; x < width; x++) {
            top &= cells.get(x) == Ingredient.EMPTY;
            bottom &= cells.get(x + (height - 1) * width) == Ingredient.EMPTY;
        }
        for (int y = 0; y < height; y++) {
            left &= cells.get(y * width) == Ingredient.EMPTY;
            right &= cells.get(y * width + width - 1) == Ingredient.EMPTY;
        }
        return top || bottom || left || right;
    }

    /** The result of the grid by the modern recipes, or empty. */
    public static ItemStack modernResult(InventoryCrafting inv, World world) {
        try {
            var level = Inventories1122.level(world);
            return find(inv, world).map(m -> Stacks1122.fromModern(m.recipe().value().assemble(m.input().input(), level.registryAccess())))
                    .orElse(ItemStack.EMPTY);
        } catch (RuntimeException | LinkageError e) {
            return ItemStack.EMPTY;
        }
    }

    /** Whether limited crafting withholds the game's recipe for this grid: one not in the player's book, special recipes excepted. */
    public static boolean modernLocked(InventoryCrafting inv, World world, net.minecraft.server.level.ServerPlayer player) {
        try {
            return find(inv, world).map(m -> !m.recipe().value().isSpecial() && !player.getRecipeBook().contains(m.recipe())).orElse(false);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * Vanilla's log to planks recipe for grids read while mods load (a sawmill, a chipper, a wood-processing machine builds its table
     * from the crafting result of every log): the modern recipe manager does not exist then, and vanilla's recipes are not in the
     * legacy registry. Only meaningful when {@link #modernResult} found nothing; empty when the grid is not one log.
     */
    public static ItemStack earlyResult(InventoryCrafting inv) {
        try {
            ItemStack only = ItemStack.EMPTY;
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                ItemStack s = inv.getStackInSlot(i);
                if (s.isEmpty()) continue;
                if (!only.isEmpty()) return ItemStack.EMPTY;
                only = s;
            }
            if (only.isEmpty()) return ItemStack.EMPTY;
            int meta = only.mcc$rawDamage() & 3;
            Object planks = legacyconnector.v1_12_2.net.minecraft.init.Blocks.PLANKS;
            if (only.getItem() == legacyconnector.v1_12_2.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_12_2.net.minecraft.init.Blocks.LOG)) {
                return new ItemStack((legacyconnector.v1_12_2.net.minecraft.block.Block) planks, 4, meta);
            }
            if (only.getItem() == legacyconnector.v1_12_2.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_12_2.net.minecraft.init.Blocks.LOG2)) {
                return new ItemStack((legacyconnector.v1_12_2.net.minecraft.block.Block) planks, 4, 4 + (meta & 1));
            }
        } catch (RuntimeException | LinkageError e) {
            // not resolvable yet: no result
        }
        return ItemStack.EMPTY;
    }

    /** What the modern recipe leaves in the grid (buckets, ...), laid out over the whole legacy grid; null when no modern recipe matches. */
    public static NonNullList<ItemStack> modernRemaining(InventoryCrafting inv, World world) {
        try {
            var match = find(inv, world);
            if (match.isEmpty()) return null;
            var m = match.get();
            var rest = m.recipe().value().getRemainingItems(m.input().input());
            NonNullList<ItemStack> out = NonNullList.withSize(inv.getSizeInventory(), ItemStack.EMPTY);
            int iw = m.input().input().width();
            for (int k = 0; k < rest.size(); k++) {
                int x = m.input().left() + k % iw, y = m.input().top() + k / iw;
                int index = x + y * inv.getWidth();
                if (index >= 0 && index < out.size()) out.set(index, Stacks1122.fromModern(rest.get(k)));
            }
            return out;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Forge's ItemCraftedEvent for a legacy result slot, through the modern event (legacy handlers hear it from the event bridge). */
    public static void firePlayerCrafted(EntityPlayer player, ItemStack stack, InventoryCrafting matrix) {
        var p = Inventories1122.player(player);
        if (p == null) return;
        var grid = new org.kylebeep.legacyconnector.v1_12_2.gui.CraftedGrid1122(matrix);
        net.neoforged.neoforge.event.EventHooks.firePlayerCraftingEvent(p, Stacks1122.toModern(stack), grid);
    }
}
