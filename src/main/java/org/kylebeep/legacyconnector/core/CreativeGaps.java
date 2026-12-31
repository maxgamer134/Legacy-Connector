package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/**
 * Blank slots in a legacy mod's creative tab. Up to 1.19.2 the creative screen drew the list a tab filled as it was, and a mod lays its tab out with
 * blank entries (null, later the empty stack): two four-piece suits a row with a gap between them (#151). A modern tab accepts no empty stack, so the
 * bridges keep the listing here and the screen gets the gaps back; the tab's contents (search, recipe viewers) stay without them.
 */
public final class CreativeGaps {
    private static final Map<ResourceLocation, List<ItemStack>> LISTED = new ConcurrentHashMap<>();
    static {
        WorldStateReset.onClientLogout(LISTED::clear);
    }

    private CreativeGaps() {}

    /** What a tab just listed, blank entries as {@link ItemStack#EMPTY}; forgotten when no stack follows a blank. */
    public static void listed(ResourceLocation tab, List<ItemStack> listing) {
        if (tab == null) return;
        boolean blank = false, gap = false;
        for (ItemStack s : listing) {
            if (s.isEmpty()) blank = true;
            else if (blank) gap = true;
        }
        if (gap) LISTED.put(tab, List.copyOf(listing));
        else LISTED.remove(tab);
    }

    /** The stacks the creative screen shows for a tab, with the blank slots its mod listed. */
    public static Collection<ItemStack> arrange(CreativeModeTab tab, Collection<ItemStack> shown) {
        if (tab == null || LISTED.isEmpty()) return shown;
        List<ItemStack> listing = LISTED.get(BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab));
        return listing == null ? shown : withGaps(shown, listing, ItemStack::isEmpty, ItemStack::isSameItemSameComponents, ItemStack.EMPTY);
    }

    /** {@code shown} with a {@code gap} for every blank entry {@code listing} has before the same stack; stacks the listing lacks stay where they are. */
    static <T> List<T> withGaps(Collection<T> shown, List<T> listing, Predicate<T> blank, BiPredicate<T, T> same, T gap) {
        List<T> out = new ArrayList<>(shown.size() + 16);
        int next = 0;
        for (T s : shown) {
            int at = next, blanks = 0;
            while (at < listing.size() && blank.test(listing.get(at))) {
                at++;
                blanks++;
            }
            if (at < listing.size() && same.test(listing.get(at), s)) {
                for (int i = 0; i < blanks; i++) out.add(gap);
                next = at + 1;
            }
            out.add(s);
        }
        return out;
    }
}
