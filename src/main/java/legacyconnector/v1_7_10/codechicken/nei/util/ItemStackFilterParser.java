package legacyconnector.v1_7_10.codechicken.nei.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import legacyconnector.v1_7_10.codechicken.nei.ItemList;
import legacyconnector.v1_7_10.codechicken.nei.NEIServerUtils;
import legacyconnector.v1_7_10.codechicken.nei.api.ItemFilter;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameData;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;

/**
 * The filters NEI's files are written in: {@code |} between alternatives, a space between conditions that all hold, {@code ,} between values,
 * {@code !} for "not"; a condition is a part of an item's name, {@code <mod:item:damage>}, {@code $} a part of an ore name, {@code tag.path=value},
 * a damage or a range of them, or {@code r/a pattern/} in the place of a name.
 */
public class ItemStackFilterParser {
    private static final Pattern DAMAGE = Pattern.compile("^\\d+(-\\d+)?$");

    private ItemStackFilterParser() {}

    /** Null for a text without a condition. */
    public static ItemFilter parse(String text) {
        List<ItemFilter> any = new ArrayList<>();
        text = text.trim();
        if (!text.isEmpty()) {
            for (String part : text.split("\\s*\\|\\s*")) {
                ItemList.AllMultiItemFilter all = parsePart(part);
                if (!all.filters.isEmpty()) any.add(all);
            }
        }
        if (any.isEmpty()) return null;
        return any.size() == 1 ? any.get(0) : new ItemList.AnyMultiItemFilter(any);
    }

    private static ItemList.AllMultiItemFilter parsePart(String part) {
        ItemList.AllMultiItemFilter all = new ItemList.AllMultiItemFilter();
        for (String word : part.split("\\s+")) {
            ItemFilter filter = parseRules(word);
            if (filter != null) all.filters.add(filter);
        }
        return all;
    }

    protected static ItemFilter parseRules(String word) {
        ItemList.AnyMultiItemFilter one = new ItemList.AnyMultiItemFilter(), none = new ItemList.AnyMultiItemFilter();
        for (String rule : word.split(",")) {
            boolean not = rule.startsWith("!");
            if (not) rule = rule.substring(1);
            ItemFilter filter;
            if (rule.startsWith("$")) filter = getOreDictFilter(rule.substring(1));
            else if (rule.startsWith("tag.")) filter = getTagFilter(rule.substring(4));
            else if (DAMAGE.matcher(rule).matches()) filter = getDamageFilter(rule);
            else if (rule.startsWith("<") && rule.endsWith(">")) filter = getStrictIdentifierFilter(rule.substring(1, rule.length() - 1));
            else filter = getStringIdentifierFilter(rule);
            if (filter != null) (not ? none : one).filters.add(filter);
        }
        ItemList.AllMultiItemFilter all = new ItemList.AllMultiItemFilter();
        if (!one.filters.isEmpty()) all.filters.add(one);
        if (!none.filters.isEmpty()) all.filters.add(new ItemList.NegatedItemFilter(none));
        return all.filters.isEmpty() ? null : all;
    }

    /** Null when the text names nothing or its pattern is broken. */
    protected static Predicate<String> getMatcher(String text) {
        if (text.length() >= 3 && text.startsWith("r/") && text.endsWith("/")) {
            try {
                Pattern pattern = Pattern.compile(text.substring(2, text.length() - 1), Pattern.CASE_INSENSITIVE);
                return s -> pattern.matcher(s).find();
            } catch (PatternSyntaxException e) {
                return null;
            }
        }
        if (text.isEmpty()) return null;
        String part = text.toLowerCase(Locale.ROOT);
        return s -> s.toLowerCase(Locale.ROOT).contains(part);
    }

    protected static ItemFilter getOreDictFilter(String text) {
        Predicate<String> matcher = getMatcher(text);
        if (matcher == null) return null;
        return stack -> {
            for (int id : OreDictionary.getOreIDs(stack)) if (matcher.test(OreDictionary.getOreName(id))) return true;
            return false;
        };
    }

    /** {@code a.b.0=value}: what is at that path; without a value, that nothing is there. */
    protected static ItemFilter getTagFilter(String text) {
        String[] parts = text.split("=", 2);
        String[] path = parts[0].split("\\.");
        Predicate<String> value = parts.length < 2 ? null : getMatcher(parts[1]);
        return stack -> {
            Object at = stack.getTagCompound();
            for (int i = 0; i < path.length && at != null; i++) {
                if (at instanceof NBTTagCompound tag) at = tag.getTag(path[i]);
                else if (at instanceof NBTTagList list) at = entry(NBTTagList.mcc$get$tagList(list), path[i]);
                else at = null;
            }
            return at == null ? value == null : value != null && value.test(at.toString());
        };
    }

    /** NEI throws at a place that is no number or not in the list; here nothing is there, and the other groups stay. */
    private static Object entry(List<?> list, String place) {
        try {
            int at = Integer.parseInt(place);
            return at >= 0 && at < list.size() ? list.get(at) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    protected static ItemFilter getDamageFilter(String text) {
        String[] range = text.split("-");
        int from = Integer.parseInt(range[0]), to = range.length == 1 ? from : Integer.parseInt(range[1]);
        return stack -> stack.getItemDamage() >= from && stack.getItemDamage() <= to;
    }

    private static ItemFilter getStrictIdentifierFilter(String text) {
        ItemStack[] named = new ItemStack[1];
        boolean[] read = new boolean[1];
        return stack -> {
            if (!read[0]) {
                named[0] = NEIServerUtils.getModdedItem(text, null);
                read[0] = true;
            }
            return named[0] != null && OreDictionary.itemMatches(named[0], stack, false);
        };
    }

    protected static ItemFilter getStringIdentifierFilter(String text) {
        Predicate<String> matcher = getMatcher(text);
        return stack -> {
            String name = GameData.getItemRegistry().getNameForObject(stack.getItem());
            return name != null && !name.isEmpty() && matcher != null && matcher.test(name);
        };
    }
}
