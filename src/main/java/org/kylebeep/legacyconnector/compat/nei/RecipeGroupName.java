package org.kylebeep.legacyconnector.compat.nei;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * What the items of a grouped page ({@link RecipeGroups}) are called: by the smallest item tag that has them all. {@code whole}: the tag holds these
 * items and no other, so the slot stands for the tag; otherwise {@code tagSize} says how many it has, and only the page's own items are ever shown.
 * {@code tag} is null when no tag fits.
 */
public record RecipeGroupName(Component title, Identifier tag, boolean whole, int items, int tagSize) {
    /** A tag names the items when they are at least this share of it: three swords are not "everything that can be enchanted". */
    private static final int SHARE = 4;

    public static RecipeGroupName of(RecipeGroups.Variants v) {
        Set<Item> items = new HashSet<>();
        boolean plain = true;
        for (int i = 0; i < v.members().size(); i++) {
            var stack = v.in(i);
            items.add(stack.getItem());
            plain &= stack.getComponentsPatch().isEmpty() && stack.getCount() == 1;
        }
        List<TagKey<Item>> tags = v.in(0).getTags().filter(t -> {
            for (Item item : items) if (!item.builtInRegistryHolder().is(t)) return false;
            return true;
        }).toList();
        TagKey<Item> best = null;
        int size = 0;
        for (TagKey<Item> t : tags) {
            int n = BuiltInRegistries.ITEM.getTag(t).map(net.minecraft.core.HolderSet::size).orElse(0);
            if (n < items.size() || n > items.size() * SHARE) continue;
            if (best == null || n < size || n == size && rank(t.location()) < rank(best.location())
                    || n == size && rank(t.location()) == rank(best.location()) && t.location().compareTo(best.location()) < 0) {
                best = t;
                size = n;
            }
        }
        if (best == null) return new RecipeGroupName(Component.translatable("legacyconnector.recipe_group.any", items.size()), null, false, items.size(), 0);
        return new RecipeGroupName(title(best.location()), best.location(), plain && size == items.size(), items.size(), size);
    }

    /** The line under the title when the page has only some of the tag's items, else null. */
    public Component part() {
        return tag == null || whole ? null : Component.translatable("legacyconnector.recipe_group.part", items, tagSize, "#" + tag);
    }

    /** The name for a slot's tooltip: the title, and under it which part of the tag the page has when it is not all of it. */
    public List<Component> lines() {
        Component title = title().copy().withStyle(net.minecraft.ChatFormatting.GRAY), part = part();
        return part == null ? List.of(title) : List.of(title, part.copy().withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }

    /** Of tags with the same items: one with a name in the game's language, then the game's own, the common ones, and the shortest. */
    static int rank(Identifier tag) {
        int space = tag.getNamespace().equals("minecraft") ? 0 : tag.getNamespace().equals("c") ? 1 : 2;
        return (net.minecraft.locale.Language.getInstance().has(key(tag)) ? 0 : 10_000) + space * 1_000 + Math.min(999, tag.getPath().length());
    }

    private static String key(Identifier tag) {
        return "tag.item." + tag.getNamespace() + "." + tag.getPath().replace('/', '.');
    }

    /** The everyday word where the tag's own name is a technical one ({@code minecraft:foot_armor}: "Boots"), else the tag's name. */
    static Component title(Identifier tag) {
        String path = tag.getPath();
        String everyday = "legacyconnector.recipe_group.tag." + path.substring(path.lastIndexOf('/') + 1);
        if (tag.getNamespace().equals("minecraft") && net.minecraft.locale.Language.getInstance().has(everyday)) return Component.translatable(everyday);
        return Component.translatableWithFallback(key(tag), spelled(tag.getPath()));
    }

    /** "beacon_payment_items": "Beacon Payment Items". */
    static String spelled(String path) {
        StringBuilder out = new StringBuilder();
        for (String word : path.substring(path.lastIndexOf('/') + 1).split("[_.-]+")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        return out.toString();
    }
}
