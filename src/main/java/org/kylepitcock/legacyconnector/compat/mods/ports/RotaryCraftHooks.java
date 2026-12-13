package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;

/** MOD-SPECIFIC: runtime side of the RotaryCraft fixes ({@code loader/.../compat/ports/RotaryCraftFixes}). */
public final class RotaryCraftHooks {
    private RotaryCraftHooks() {}

    /** ItemEnginePlacer tooltip: the damage line only for a damaged engine. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean damageLine(List list, Object line, int damage) {
        return damage > 0 && list.add(line);
    }

    /** ItemMulti: a belt or chain used on no hub forgets the stored hub ("end1"), nothing else. */
    public static void clearHub(ItemStack stack) {
        NBTTagCompound tag = ItemStack.mcc$get$stackTagCompound(stack);
        if (tag == null) return;
        tag.removeTag("end1");
        if (tag.hasNoTags()) ItemStack.mcc$set$stackTagCompound(stack, null);
    }

    /**
     * Worktable uncrafting (BUGS.md #3456): the gearbox's stored bearing type, or the gearbox's own type when the "bearing" tag is missing or
     * names no type (1.7.10 called {@code GearboxTypes.valueOf("")} and crashed on gearboxes made before bearings were stored).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Enum<?> bearing(String name, Enum<?> fallback) {
        if (fallback == null || name == null || name.isEmpty()) return fallback;
        try {
            return Enum.valueOf((Class) fallback.getDeclaringClass(), name);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private static final java.util.Set<String> LIQUID_OXYGEN = java.util.Set.of("oxygen", "rc liquid oxygen", "liquidoxygen", "liquid oxygen", "lox");

    /**
     * Pulse jet furnace (BUGS.md #3449): the accelerant tank takes liquid oxygen from other mods too, as the handbook says ("Can accept liquid
     * oxygen accelerant"); 1.7.10 compared with the one fluid registered as "oxygen".
     */
    public static boolean oxygen(Object fluid, Object registeredOxygen) {
        if (fluid == null) return false;
        if (fluid.equals(registeredOxygen)) return true;
        return fluid instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid f && f.getName() != null && LIQUID_OXYGEN.contains(f.getName().toLowerCase(java.util.Locale.ROOT));
    }

    /** Crafting pattern screen (BUGS.md #3408): a double-click collects only from the player's inventory, never from the ghost recipe grid. */
    public static boolean patternMerge(legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot) {
        return slot != null && slot.inventory instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
    }

    /** Gearbox cooling (BUGS.md #3280): a running gearbox that generates heat does not cool at the same time (it heated and cooled every tick). */
    public static int coolStep(int cool, int omega, boolean heats) {
        return omega > 0 && heats ? 0 : cool;
    }

    /**
     * Blast furnace recipe slots (BUGS.md #3291): an item of a shapeless recipe (ReactorCraft's cadmium-indium-silver alloy) fits any of the
     * nine slots; 1.7.10 asked for its position in the recipe, which a shapeless recipe does not have, so no slot accepted it.
     */
    public static boolean blastSlot(java.util.Collection<?> slots, Object index, Object crafting, ItemStack is) {
        if (slots != null && slots.contains(index)) return true;
        if (is == null || crafting == null) return false;
        Object recipe = Reflect.get(crafting, "recipe");
        List<?> inputs;
        if (recipe instanceof legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapelessRecipes s) inputs = s.recipeItems;
        else if (recipe instanceof legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapelessOreRecipe s) inputs = s.getInput();
        else return false;
        for (Object input : inputs) {
            if (input instanceof ItemStack target && legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.itemMatches(target, is, false)) return true;
            if (input instanceof java.util.Collection<?> options) {
                for (Object o : options) {
                    if (o instanceof ItemStack target && legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.itemMatches(target, is, false)) return true;
                }
            }
        }
        return false;
    }

    private static final Class<?>[] NONE = {};

    /**
     * AutoCrafter.tryCrafting (BUGS.md #3406, #3407), the 1.7.10 method with two fixes. Missing ingredients are still crafted from other
     * pattern slots, but the intermediates are only reserved in their output slots; every ingredient is then counted again, and only when the
     * whole recipe is present is anything taken. 1.7.10 deleted the intermediates as soon as they were made, without counting the other
     * ingredients again (an intermediate could use them up, and the item was made without them), and a cycle that failed afterwards voided the
     * intermediates it had made.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean tryCraft(Object self, int i, ItemStack out, ItemStack[] items, int d) {
        if (self == null || out == null || items == null) return false;
        ItemStack[] inv = (ItemStack[]) Reflect.get(self, "inv");
        int slot = i + 18;
        int size = inv[slot] != null ? ItemStack.mcc$get$stackSize(inv[slot]) : 0;
        int made = ItemStack.mcc$get$stackSize(out);
        if (inv[slot] != null && !(match(self, out, inv[slot]) && size + made <= out.getMaxStackSize())) return false;
        if (inv[i + 36] != null) return false;
        Class<?> mapClass = Reflect.modClass(self, "Reika.DragonAPI.Instantiable.Data.Maps.ItemHashMap");
        if (mapClass == null) return false;
        Object counts;
        try {
            counts = mapClass.getConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        Class<?>[] key = {ItemStack.class};
        for (int k = 0; k < 9 && k < items.length; k++) {
            if (items[k] == null) continue;
            Integer req = (Integer) Reflect.invoke(counts, "get", key, items[k]);
            Reflect.invoke(counts, "put", new Class<?>[] {ItemStack.class, Object.class}, items[k], (req == null ? 0 : req) + 1);
        }
        java.util.List<ItemStack> keys = new java.util.ArrayList<>((java.util.Collection<ItemStack>) Reflect.invoke(counts, "keySet", NONE));
        java.util.Map<ItemStack, java.util.Map<Integer, Integer>> reserved = new java.util.IdentityHashMap<>();
        for (ItemStack is : keys) {
            if (match(self, out, is)) continue;
            int req = (Integer) Reflect.invoke(counts, "get", key, is);
            int missing = req - available(self, is) - total(reserved.get(is));
            if (missing <= 0) continue;
            if (d >= 40) return false;
            if (!Boolean.TRUE.equals(Reflect.invoke(self, "canCraftIntermediates", new Class<?>[] {ItemStack.class, mapClass}, out, counts))) return false;
            java.util.Map<Integer, Integer> mine = reserved.computeIfAbsent(is, k -> new java.util.HashMap<>());
            int run = 0;
            for (int s = 0; s < 18 && run < missing; s++) {
                ItemStack sub = (ItemStack) Reflect.invoke(self, "getSlotRecipeOutput", new Class<?>[] {int.class}, s);
                if (sub == null || !match(self, is, sub)) continue;
                int each = Math.max(1, ItemStack.mcc$get$stackSize(sub));
                while (run < missing && Boolean.TRUE.equals(Reflect.invoke(self, "attemptSlotCrafting", new Class<?>[] {int.class, int.class}, s, d + 1))) {
                    int add = Math.min(each, missing - run);
                    run += each;
                    mine.merge(s, add, Integer::sum);
                }
            }
            if (run < missing) return false; // what was made stays in the output slots
        }
        // count everything again: an intermediate may have used up another ingredient of this recipe
        for (ItemStack is : keys) {
            int req = (Integer) Reflect.invoke(counts, "get", key, is);
            if (available(self, is) + total(reserved.get(is)) < req) return false;
        }
        for (ItemStack is : keys) {
            java.util.Map<Integer, Integer> mine = reserved.get(is);
            if (mine == null) continue;
            int req = (Integer) Reflect.invoke(counts, "get", key, is);
            int take = Math.max(0, req - available(self, is));
            for (java.util.Map.Entry<Integer, Integer> e : mine.entrySet()) {
                if (take <= 0) break;
                int s = e.getKey() + 18;
                if (inv[s] == null) continue;
                int n = Math.min(take, Math.min(e.getValue(), ItemStack.mcc$get$stackSize(inv[s])));
                ItemStack.mcc$set$stackSize(inv[s], ItemStack.mcc$get$stackSize(inv[s]) - n);
                if (ItemStack.mcc$get$stackSize(inv[s]) <= 0) inv[s] = null;
                take -= n;
            }
        }
        size = inv[slot] != null ? ItemStack.mcc$get$stackSize(inv[slot]) : 0;
        Reflect.invoke(self, "craft", new Class<?>[] {int.class, int.class, ItemStack.class, mapClass}, slot, size, out, counts);
        return true;
    }

    private static boolean match(Object self, ItemStack a, ItemStack b) {
        Class<?> helper = Reflect.modClass(self, "Reika.DragonAPI.Libraries.Registry.ReikaItemHelper");
        return helper != null && Boolean.TRUE.equals(Reflect.invoke(helper, "matchStacks", new Class<?>[] {ItemStack.class, ItemStack.class}, a, b));
    }

    private static int available(Object self, ItemStack is) {
        return ((Number) Reflect.invoke(self, "getAvailableIngredients", new Class<?>[] {ItemStack.class}, is)).intValue();
    }

    private static int total(java.util.Map<Integer, Integer> reserved) {
        int n = 0;
        if (reserved != null) for (int v : reserved.values()) n += v;
        return n;
    }

    /** Meat grinder: sheep give mutton (DragonAPI's food table predates it). */
    public static ItemStack foodItem(ItemStack food, Object living) {
        if (food != null || !(living instanceof Entity e) || !(e.mcc$entity() instanceof net.minecraft.world.entity.animal.Sheep)) return food;
        return ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.MUTTON));
    }

    /**
     * Reservoir combining: the second reservoir stays in the grid, empty (the recipe's crafting remainder). 1.7.10 tagged the result and
     * handed it back from an ItemCraftedEvent, which automated crafting never posts. {@code basicItem} is the recipe's empty reservoir.
     */
    public static ItemStack[] reservoirRemainder(Object recipe, InventoryCrafting grid) {
        ItemStack[] out = new ItemStack[grid.getSizeInventory()];
        int filled = 0, last = -1;
        for (int i = 0; i < out.length; i++) {
            if (grid.getStackInSlot(i) == null) continue;
            filled++;
            last = i;
        }
        if (filled == 2 && Reflect.get(recipe, "basicItem") instanceof ItemStack empty) out[last] = empty.copy();
        return out;
    }
}
