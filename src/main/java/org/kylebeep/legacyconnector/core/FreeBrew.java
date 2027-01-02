package org.kylebeep.legacyconnector.core;

import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A brewing stand needed no fuel up to 1.8.9. When a mod of such a version puts the ingredient or a bottle into the game's stand by its machine, pipe or code,
 * that filling brews without fuel ({@code brewing.legacyMachines}): the stand notes what lay in it then and starts the brew itself if nothing else was put in or
 * taken out since. No fuel charge is given. With fuel or blaze powder in the stand the game's own rule runs and uses it.
 */
public final class FreeBrew {
    /** The slots the brew depends on: three bottles and the ingredient. The fifth is the fuel. */
    public static final int SLOTS = 4;

    /** Implemented on the game's brewing stand (BrewingStandFreeBrewMixin). */
    public interface Stand {
        void legacyconnector$fed();
    }

    /** Set while a player's click in a container is handled: what it puts anywhere, a mod's own window included, was put there by hand. */
    private static final ThreadLocal<Boolean> BY_HAND = ThreadLocal.withInitial(() -> false);

    private FreeBrew() {}

    /** Runs {@code click}, a player's click in a container. */
    public static void byHand(Runnable click) {
        boolean outer = BY_HAND.get();
        BY_HAND.set(true);
        try {
            click.run();
        } finally {
            BY_HAND.set(outer);
        }
    }

    /** An old mod put {@code stack} into {@code slot} of {@code container}; nothing happens for another container. */
    public static void fed(Container container, int slot, ItemStack stack) {
        if (container instanceof Stand stand && slot >= 0 && slot < SLOTS && !stack.isEmpty() && !BY_HAND.get() && LegacyConfig.freeBrewing()) stand.legacyconnector$fed();
    }

    /** What {@link #starts} compares with. */
    public static NonNullList<ItemStack> snapshot(List<ItemStack> items) {
        NonNullList<ItemStack> out = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        for (int i = 0; i < SLOTS; i++) out.set(i, items.get(i).copy());
        return out;
    }

    /** Whether an idle stand holding {@code items} starts without fuel; {@code filled} is what the mod left in it, null when no mod did. */
    public static boolean starts(List<ItemStack> filled, List<ItemStack> items, int brewTime, int fuel) {
        if (filled == null || brewTime > 0 || fuel > 0 || items.get(SLOTS).is(Items.BLAZE_POWDER)) return false;
        for (int i = 0; i < SLOTS; i++) {
            if (!ItemStack.matches(filled.get(i), items.get(i))) return false;
        }
        return true;
    }
}
