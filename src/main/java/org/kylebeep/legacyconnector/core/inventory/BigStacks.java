package org.kylebeep.legacyconnector.core.inventory;

import java.nio.file.Files;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Stack sizes above the present game's 99. Up to 1.20.4 {@code setMaxStackSize} took any number, and mods and scripts use it (a material that stacks to 1024, a
 * pack where everything stacks to 8192). The 99 of 1.21.1 is a check of its codecs alone: of a saved stack's count, which {@code ItemStackSavedCountsMixin}
 * lifts where old mods or their scripts run ({@link #saved}), and of a {@code max_stack_size} set on one stack. An item's default is never written, and counts
 * go over the network in full. What a slot takes is the inventory's own matter: 99, more where a coremod raised the old inventories' 64 (StackLimits1122).
 */
public final class BigStacks {
    private BigStacks() {}

    /** Two stacks of this size still add up within an int. */
    public static final int MOST = 1_000_000_000;

    /** What an old item may stack to. */
    public static int ofItem(int asked) {
        return Math.max(1, Math.min(MOST, asked));
    }

    /** {@link #ofItem} for a script, which may run without any old mod: no more than can be saved. */
    public static int ofScript(int asked) {
        return Math.min(saved() ? MOST : Item.ABSOLUTE_MAX_STACK_SIZE, ofItem(asked));
    }

    /**
     * An old mod or script gave one of the game's own items another stack size ({@code Items.SNOWBALL.setMaxStackSize(64)}): the items of today that were it
     * take it, one for each metadata where it had subtypes. A thing that wears stays at one per stack, as 1.21.1 requires.
     */
    public static void follow(java.util.function.IntFunction<Item> ofMeta, boolean subtypes, int asked) {
        int size = ofItem(asked);
        for (int meta = 0; meta < (subtypes ? 128 : 1); meta++) follow(ofMeta.apply(meta), size);
    }

    /** A single legacy item that split into a known pair of modern items. */
    public static void followPair(Item first, Item second, int asked) {
        int size = ofItem(asked);
        follow(first, size);
        follow(second, size);
    }

    private static void follow(Item item, int size) {
        if (item == null || item == Items.AIR || item == Items.BARRIER) return; // the barrier stands for a metadata without an item
        var have = item.components();
        if (have.getOrDefault(DataComponents.MAX_STACK_SIZE, 1) == size || size > 1 && have.has(DataComponents.MAX_DAMAGE)) return;
        item.components = DataComponentMap.builder().addAll(have).set(DataComponents.MAX_STACK_SIZE, size).build();
    }

    private static Boolean saved;

    /** Whether a stack of more than 99 can be saved in this game. Asked first when the game makes its stack codec, and the same answer from then on. */
    public static synchronized boolean saved() {
        if (saved == null) saved = org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.needed() || !org.kylebeep.legacyconnector.core.LegacyMods.isEmpty() || scripts();
        return saved;
    }

    private static boolean scripts() {
        try {
            return Files.isDirectory(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("legacy-scripts"));
        } catch (RuntimeException | LinkageError e) {
            return false; // no game directory: a test
        }
    }

    /**
     * Puts into an empty slot what it takes; what is left stays in {@code stack}. {@code Container.setItem} cuts a stack to the slot's limit and the rest is
     * gone: a hopper that took up a dropped stack of 2000 kept 99 of them.
     */
    public static void put(Container into, int slot, ItemStack stack) {
        into.setItem(slot, stack.split(Math.max(1, into.getMaxStackSize(stack))));
    }

    /** How many of a stack that falls out of an inventory one item entity takes: {@code usual}, or an eighth to half of a full stack where it holds more than 99. */
    public static int piece(ItemStack stack, int usual, RandomSource random) {
        if (stack.getCount() <= Item.ABSOLUTE_MAX_STACK_SIZE) return usual;
        int full = Math.max(stack.getMaxStackSize(), Item.ABSOLUTE_MAX_STACK_SIZE), least = full / 8 + 1, most = full / 2 + 1;
        return Math.max(usual, least + random.nextInt(most - least + 1));
    }
}
