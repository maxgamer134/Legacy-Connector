package org.kylebeep.legacyconnector.api;

import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.api.internal.ItemGroupFinder;

/**
 * The groups EMI's list folds into one entry each, where an add-on of EMI can do that (Reliable EMI) (API 0.5). The layer itself shows the groups that a pack's
 * NEI file and the old mods name. An addon can find more of them, for items nobody grouped.
 */
public final class LegacyItemGroups {
    private LegacyItemGroups() {}

    /** Who has put an item into a group already. */
    public enum Grouped {
        NOT,
        /** The pack's NEI file or an old mod: the item stays there, whatever the addon answers. */
        BY_PACK,
        /** The EMI add-on, by a tag of the item. A group of the addon comes before that one. */
        BY_TAG
    }

    /**
     * An item of EMI's list.
     *
     * @param id       its name in the game's registry
     * @param stacks   its stacks in the list, in the list's order; not to be changed
     * @param kindOf   the same object for all items that are one item in their old mod (its damage values); null for an item of no old mod
     * @param oreNames its ore dictionary names
     */
    public record Listed(ResourceLocation id, List<ItemStack> stacks, @Nullable Object kindOf, Set<String> oreNames, Grouped grouped) {}

    /**
     * Items that fold into one entry: always with all of their stacks.
     *
     * @param key  what the player's settings remember the group by, a path of lower case letters, digits and {@code / . _ -}; the same at every start
     * @param name what is shown
     */
    public record Group(String key, String name, List<ResourceLocation> items) {}

    /** Finds groups. */
    @FunctionalInterface
    public interface Finder {
        /**
         * Asked on a thread of EMI's each time its list is made.
         *
         * @param items      every item of the list, the game's and modern mods' too
         * @param fileOfPack whether the pack brings a NEI file of groups: then its author chose what is grouped
         * @return the groups, the first ones first; an item that is in two of them goes to the first
         */
        List<Group> find(List<Listed> items, boolean fileOfPack);
    }

    /**
     * Has {@code finder} asked from now on. Once, while the game loads.
     *
     * @throws IllegalStateException when another addon finds them already
     */
    public static void findWith(Finder finder) {
        ItemGroupFinder.findWith(finder);
    }
}
