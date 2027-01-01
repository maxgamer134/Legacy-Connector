package legacyconnector.v1_12_2.mezz.jei.startup;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import legacyconnector.v1_12_2.mezz.jei.api.ISubtypeRegistry;
import legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil;
import legacyconnector.v1_12_2.mezz.jei.util.Log;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;

/**
 * JEI 4's (1.12.2) stack helper: the one {@code IJeiHelpers.getStackHelper()} hands out and plugins cast to, and the one recipe transfer
 * handlers of their own construct or take from {@code Internal.getStackHelper()} to match a recipe's inputs against the open container.
 */
public class StackHelper implements legacyconnector.v1_12_2.mezz.jei.api.recipe.IStackHelper {
    /** What {@link #getUniqueIdentifierForStack} tells apart: subtypes, items only, or everything (a stack no interpreter knows with its tag). */
    public enum UidMode {
        NORMAL, WILDCARD, FULL
    }

    private volatile ISubtypeRegistry subtypeRegistry;

    /** The layer's own helper: it is made before the plugins' subtype registry, see {@link #mcc$subtypes}. */
    public StackHelper() {
    }

    public StackHelper(ISubtypeRegistry subtypeRegistry) {
        this.subtypeRegistry = subtypeRegistry;
    }

    public final void mcc$subtypes(ISubtypeRegistry subtypeRegistry) {
        this.subtypeRegistry = subtypeRegistry;
    }

    /** What {@link #getMatchingItems} found: input number (among the recipe's inputs, in slot order) to container slot, and the slots it could not fill. */
    public static class MatchingItemsResult {
        public final Map<Integer, Integer> matchingItems = new HashMap<>();
        public final List<Integer> missingItems = new ArrayList<>();
    }

    /**
     * JEI 4: takes one matching stack out of {@code availableItemStacks} (container slot to stack, consumed as matched) for every input
     * ingredient of the recipe, in slot order. A match is recorded under the input's number among the inputs, a missing one under its slot.
     */
    public MatchingItemsResult getMatchingItems(Map<Integer, ItemStack> availableItemStacks,
            Map<Integer, ? extends legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiIngredient<ItemStack>> ingredientsMap) {
        MatchingItemsResult result = new MatchingItemsResult();
        int recipeSlotNumber = -1;
        for (Integer key : new TreeSet<>(ingredientsMap.keySet())) {
            var ingredient = ingredientsMap.get(key);
            if (ingredient == null || !ingredient.isInput()) continue;
            recipeSlotNumber++;
            List<ItemStack> required = ingredient.getAllIngredients();
            if (required == null || required.isEmpty()) continue;
            Integer matching = containsAnyStackIndexed(availableItemStacks, required);
            if (matching == null) {
                result.missingItems.add(key);
            } else {
                ItemStack stack = availableItemStacks.get(matching);
                stack.shrink(1);
                if (stack.isEmpty()) availableItemStacks.remove(matching);
                result.matchingItems.put(recipeSlotNumber, matching);
            }
        }
        return result;
    }

    /** The key of the first available stack equivalent to one of the required stacks (required stacks in order). */
    public Integer containsAnyStackIndexed(Map<Integer, ItemStack> available, Iterable<ItemStack> required) {
        for (ItemStack r : required) {
            if (r == null || r.isEmpty()) continue;
            for (var e : available.entrySet()) if (e.getValue() != null && !e.getValue().isEmpty() && isEquivalent(e.getValue(), r)) return e.getKey();
        }
        return null;
    }

    /** The first stack of the first list that is one of the second list's, those in their order. */
    @Override
    public ItemStack containsAnyStack(Iterable<ItemStack> stacks, Iterable<ItemStack> contains) {
        if (stacks == null || contains == null) return null;
        for (var c : contains) {
            if (c == null || c.isEmpty()) continue;
            for (var s : stacks) if (s != null && !s.isEmpty() && isEquivalent(c, s)) return s;
        }
        return null;
    }

    /** The first of the stacks that is the same as {@code contains}, or null. */
    public ItemStack containsStack(Iterable<ItemStack> stacks, ItemStack contains) {
        return containsAnyStack(stacks, java.util.Collections.singletonList(contains));
    }

    /** Whether each stack of either list is in the other. */
    public boolean containsSameStacks(java.util.Collection<ItemStack> stacks, java.util.Collection<ItemStack> contains) {
        for (ItemStack c : contains) if (containsStack(stacks, c) == null) return false;
        for (ItemStack s : stacks) if (containsStack(contains, s) == null) return false;
        return true;
    }

    /** The ore name whose stacks are exactly these, or null; a single stack has none. */
    public String getOreDictEquivalent(java.util.Collection<ItemStack> itemStacks) {
        if (itemStacks.size() < 2) return null;
        ItemStack first = itemStacks.iterator().next();
        if (first == null || first.isEmpty()) return null;
        for (int id : OreDictionary.getOreIDs(first)) {
            String name = OreDictionary.getOreName(id);
            if (containsSameStacks(itemStacks, getAllSubtypes(OreDictionary.getOres(name)))) return name;
        }
        return null;
    }

    /** What the ingredient takes; the raw stacks' subtypes when it lists nothing itself. */
    public List<ItemStack> getMatchingStacks(Ingredient ingredient) {
        if (ingredient == Ingredient.EMPTY) return java.util.Collections.emptyList();
        ItemStack[] matching = ingredient.getMatchingStacks();
        if (matching == null) return java.util.Collections.emptyList();
        return matching.length > 0 ? java.util.Arrays.asList(matching) : getAllSubtypes(java.util.Arrays.asList(ingredient.mcc$listedStacks()));
    }

    /** The stack itself, or for the wildcard damage every stack the item lists in its creative tabs. */
    @Override
    public List<ItemStack> getSubtypes(ItemStack itemStack) {
        if (itemStack == null || itemStack.isEmpty()) return java.util.Collections.emptyList();
        if (itemStack.getItemDamage() != OreDictionary.WILDCARD_VALUE) return java.util.Collections.singletonList(itemStack);
        NonNullList<ItemStack> subtypes = NonNullList.create();
        addSubtypes(subtypes, itemStack);
        return subtypes;
    }

    private void addSubtypes(List<ItemStack> into, ItemStack wildcard) {
        Item item = wildcard.getItem();
        for (CreativeTabs tab : item.getCreativeTabs()) {
            if (tab == null) {
                ItemStack copy = wildcard.copy();
                copy.setItemDamage(0);
                into.add(copy);
            } else {
                addSubItems(into, item, wildcard.getCount(), tab);
            }
        }
    }

    public void addSubtypesToList(List<ItemStack> subtypeList, Item item) {
        for (CreativeTabs tab : item.getCreativeTabs()) {
            if (tab == null) subtypeList.add(new ItemStack(item, 1));
            else addSubItems(subtypeList, item, 1, tab);
        }
    }

    private static void addSubItems(List<ItemStack> into, Item item, int stackSize, CreativeTabs tab) {
        NonNullList<ItemStack> listed = NonNullList.create();
        try {
            item.getSubItems(tab, listed);
        } catch (RuntimeException | LinkageError e) {
            Log.get().warn("Caught a crash while getting sub-items of {}", item, e);
        }
        for (ItemStack stack : listed) {
            if (stack == null || stack.isEmpty()) {
                Log.get().warn("Found an empty subItem of {}", item);
            } else if (stack.getMetadata() == OreDictionary.WILDCARD_VALUE) {
                Log.get().error("Found an subItem of {} with wildcard metadata: {}", item, ErrorUtil.getItemStackInfo(stack));
            } else if (stack.getCount() != stackSize) {
                ItemStack copy = stack.copy();
                copy.setCount(stackSize);
                into.add(copy);
            } else {
                into.add(stack);
            }
        }
    }

    /** The subtypes of all stacks, lists inside the list included. Null entries stay, unless there is nothing else. */
    @Override
    public List<ItemStack> getAllSubtypes(Iterable<?> stacks) {
        if (stacks == null) return java.util.Collections.emptyList();
        List<ItemStack> out = new ArrayList<>();
        addAllSubtypes(out, stacks);
        for (ItemStack s : out) if (s != null) return out;
        return java.util.Collections.emptyList();
    }

    private void addAllSubtypes(List<ItemStack> into, Iterable<?> stacks) {
        for (Object o : stacks) {
            if (o instanceof ItemStack s) {
                if (s.isEmpty()) continue;
                if (s.getItemDamage() == OreDictionary.WILDCARD_VALUE) addSubtypes(into, s);
                else into.add(s);
            } else if (o instanceof Iterable<?> nested) {
                addAllSubtypes(into, nested);
            } else if (o != null) {
                Log.get().error("Unknown object found: {}", o);
            } else {
                into.add(null);
            }
        }
    }

    @Override
    public List<List<ItemStack>> expandRecipeItemStackInputs(List<?> inputs) {
        return inputs == null ? java.util.Collections.emptyList() : expandRecipeItemStackInputs(inputs, true);
    }

    /** One list for each slot, with or without the subtypes of wildcard stacks. */
    public List<List<ItemStack>> expandRecipeItemStackInputs(List<?> inputs, boolean expandSubtypes) {
        List<List<ItemStack>> out = new ArrayList<>();
        for (Object o : inputs) out.add(toItemStackList(o, expandSubtypes));
        return out;
    }

    @Override
    public NonNullList<ItemStack> toItemStackList(Object stacks) {
        return stacks == null ? NonNullList.create() : toItemStackList(stacks, true);
    }

    /** The stacks behind a recipe's entry (a stack, an ore name, an ingredient, or lists of them), each subtype once. */
    public NonNullList<ItemStack> toItemStackList(Object stacks, boolean expandSubtypes) {
        var out = new UniqueItemStackListBuilder(this);
        collect(out, stacks, expandSubtypes);
        return out.build();
    }

    private void collect(UniqueItemStackListBuilder into, Object o, boolean expandSubtypes) {
        if (o instanceof ItemStack s) {
            if (expandSubtypes && s.getMetadata() == OreDictionary.WILDCARD_VALUE) getSubtypes(s).forEach(into::add);
            else into.add(s);
        } else if (o instanceof String ore) {
            for (ItemStack s : OreDictionary.getOres(ore)) collect(into, s, expandSubtypes);
        } else if (o instanceof Ingredient ingredient) {
            for (ItemStack s : getMatchingStacks(ingredient)) collect(into, s, expandSubtypes);
        } else if (o instanceof Iterable<?> list) {
            for (Object e : list) collect(into, e, expandSubtypes);
        } else if (o instanceof Object[] array) {
            for (Object e : array) collect(into, e, expandSubtypes);
        } else if (o != null) {
            Log.get().error("Unknown object found: {}", o);
        }
    }

    /** The same item and subtype, whatever else their tags say ({@link #getUniqueIdentifierForStack}). */
    @Override
    public boolean isEquivalent(ItemStack a, ItemStack b) {
        if (a == b) return true;
        if (a == null || b == null || a.getItem() != b.getItem()) return false;
        if (a.isEmpty() || b.isEmpty()) return a.isEmpty() && b.isEmpty();
        return getUniqueIdentifierForStack(a).equals(getUniqueIdentifierForStack(b));
    }

    @Override
    public String getUniqueIdentifierForStack(ItemStack stack) {
        return getUniqueIdentifierForStack(stack, UidMode.NORMAL);
    }

    /**
     * The item's name, then what tells its subtype: the answer of the item's interpreter, or the metadata of an item with subtypes. A stack of the
     * wildcard damage has the name alone.
     */
    public String getUniqueIdentifierForStack(ItemStack stack, UidMode mode) {
        ErrorUtil.checkNotEmpty(stack, "stack");
        var name = stack.getItem().getRegistryName();
        if (name == null) throw new IllegalStateException("Item has no registry name: " + ErrorUtil.getItemStackInfo(stack));
        int metadata = stack.getMetadata();
        if (mode == UidMode.WILDCARD || metadata == OreDictionary.WILDCARD_VALUE) return name.toString();
        var subtypes = subtypeRegistry;
        String subtype = subtypes != null && subtypes.hasSubtypeInterpreter(stack) ? subtypes.getSubtypeInfo(stack) : null;
        if (subtype != null) return subtype.isEmpty() ? name.toString() : name + ":" + subtype;
        if (mode == UidMode.FULL) {
            NBTTagCompound saved = stack.serializeNBT();
            NBTTagCompound tag = (NBTTagCompound) saved.getCompoundTag("tag").copy();
            if (saved.hasKey("ForgeCaps") && !saved.getCompoundTag("ForgeCaps").isEmpty()) tag.setTag("ForgeCaps", saved.getCompoundTag("ForgeCaps"));
            return name + ":" + metadata + (tag.isEmpty() ? "" : ":" + tag);
        }
        return stack.getHasSubtypes() ? name + ":" + metadata : name.toString();
    }
}
