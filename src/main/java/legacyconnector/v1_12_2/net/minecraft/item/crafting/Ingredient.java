package legacyconnector.v1_12_2.net.minecraft.item.crafting;

import com.google.common.base.Predicate;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/** One slot of a recipe: the stacks that fit it. */
public class Ingredient implements Predicate<ItemStack> {
    /** Every ingredient there is: one that nobody uses any more may go. */
    private static final java.util.Set<Ingredient> INSTANCES = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    /** The empty slot of a pattern: it fits exactly the empty stack (as in 1.12, where it overrides {@code apply}). */
    public static final Ingredient EMPTY = new Ingredient(new ItemStack[0]) {
        @Override
        public boolean apply(ItemStack input) {
            return input != null && input.isEmpty();
        }
    };

    private final ItemStack[] matchingStacks;
    /** What the ingredient was made from (stacks, or an ore dictionary name), for translating recipes. */
    public Object mcc$source;
    /** Set for an ingredient of one of the game's own recipes: what that recipe takes of the game's and modern mods' items. */
    public org.kylebeep.legacyconnector.v1_12_2.bridge.GameCell1122 mcc$game;

    protected Ingredient(ItemStack... stacks) {
        this.matchingStacks = stacks == null ? new ItemStack[0] : stacks;
        synchronized (INSTANCES) {
            INSTANCES.add(this);
        }
    }

    /** Forge's constructor for subclasses that compute their own matches (they override getMatchingStacks/apply). */
    protected Ingredient(int size) {
        this(new ItemStack[0]);
    }

    /** The stacks to show or choose from: a wildcard is the item's subtypes and an empty stack is left out, as in Forge. */
    public ItemStack[] getMatchingStacks() {
        ItemStack[] known = mcc$shown;
        if (known != null) return known;
        boolean other = false;
        for (ItemStack s : matchingStacks) other |= s == null || s.isEmpty() || s.mcc$rawDamage() == 32767;
        known = other ? mcc$exploded().toArray(new ItemStack[0]) : matchingStacks;
        mcc$shown = known;
        return known;
    }

    private ItemStack[] mcc$shown;

    /** For the layer's conversions: the stacks as listed, a wildcard still one; a class with its own matching stacks answers. */
    public ItemStack[] mcc$listedStacks() {
        return getClass() == Ingredient.class || !org.kylebeep.legacyconnector.v1_12_2.adapter.LegacyOverrideLookup1122
                .declaredBelow(getClass(), java.util.Set.of(Ingredient.class), "getMatchingStacks") ? matchingStacks : getMatchingStacks();
    }

    @Override
    public boolean apply(ItemStack input) {
        if (input == null) return false;
        if (mcc$game != null) {
            Boolean taken = mcc$game.takes(input);
            if (taken != null) return taken;
        }
        for (ItemStack s : matchingStacks) {
            if (s.getItem() == input.getItem()) {
                int meta = s.getMetadata(); // both ask the item, as in the game
                if (meta == 32767 || meta == input.getMetadata()) return true;
            }
        }
        return false;
    }

    /** The matching stacks packed as recipe-helper ids (item id and metadata; wildcards expanded to the item's subtypes), sorted. */
    public it.unimi.dsi.fastutil.ints.IntList getValidItemStacksPacked() {
        it.unimi.dsi.fastutil.ints.IntArrayList packed = new it.unimi.dsi.fastutil.ints.IntArrayList();
        for (ItemStack stack : mcc$exploded()) packed.add(legacyconnector.v1_12_2.net.minecraft.client.util.RecipeItemHelper.pack(stack));
        packed.sort(it.unimi.dsi.fastutil.ints.IntComparators.NATURAL_COMPARATOR);
        return packed;
    }

    /** The stacks given to the constructor, a wildcard as the item's subtypes. */
    private java.util.List<ItemStack> mcc$exploded() {
        return mcc$explode(java.util.Arrays.asList(matchingStacks));
    }

    /** The stacks, a wildcard as the item's subtypes: what it lists for the search tab, so none for an item without a creative tab. */
    protected static java.util.List<ItemStack> mcc$explode(java.util.List<ItemStack> stacks) {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (ItemStack stack : stacks) {
            if (stack == null || stack.isEmpty()) continue;
            if (stack.mcc$rawDamage() == 32767) {
                legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> subs = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.create();
                try {
                    stack.getItem().getSubItems(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.SEARCH, subs);
                } catch (RuntimeException | LinkageError e) {
                    // the item lists no subtypes outside the client
                    if (subs.isEmpty()) subs.add(new ItemStack(stack.getItem()));
                }
                out.addAll(subs);
            } else {
                out.add(stack);
            }
        }
        return out;
    }

    /** Forge: every ingredient forgets what it packed; the items may have other numbers from now on. */
    public static void invalidateAll() {
        java.util.List<Ingredient> all;
        synchronized (INSTANCES) {
            all = new java.util.ArrayList<>(INSTANCES);
        }
        for (Ingredient ingredient : all) if (ingredient != null) ingredient.invalidate();
    }

    /** Forge: drops cached match data after the ingredient's contents changed. */
    protected void invalidate() {
        mcc$shown = null;
    }

    /** Whether item and subtype say it all: a shapeless recipe of such ingredients only counts items, it never asks {@link #apply}. */
    public boolean isSimple() {
        if (this == EMPTY) return true;
        for (ItemStack stack : matchingStacks) {
            if (stack != null && !stack.isEmpty() && stack.getItem().isDamageable()) return false;
        }
        return !mcc$exploded().isEmpty();
    }

    /** Whether {@link #apply} has more to say than the listed stacks: a recipe of the data pack then asks this object. */
    public boolean mcc$ownMatching() {
        return false;
    }

    /** One item stands for all its kinds. */
    public static Ingredient fromItem(Item item) {
        return fromStacks(new ItemStack(item, 1, 32767));
    }

    /** Several items stand for their plain kind only (damage 0), and so does one given this way: not what {@link #fromItem} makes. */
    public static Ingredient fromItems(Item... items) {
        ItemStack[] stacks = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) stacks[i] = new ItemStack(items[i]);
        return fromStacks(stacks);
    }

    public static Ingredient fromStacks(ItemStack... stacks) {
        boolean empty = true;
        for (ItemStack s : stacks) empty &= s == null || s.isEmpty();
        if (empty) return EMPTY;
        Ingredient ing = new Ingredient(stacks);
        ing.mcc$source = stacks;
        return ing;
    }

    public static Ingredient fromBlock(Block block) {
        return fromStacks(new ItemStack(block, 1, 32767));
    }

    /** One ingredient matching what any of the given ingredients matches. */
    public static Ingredient merge(java.util.Collection<Ingredient> parts) {
        return new legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CompoundIngredient(parts);
    }
}
