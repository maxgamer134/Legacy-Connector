package org.kylebeep.legacyconnector.compat.nei;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The names of groups of items in a recipe viewer's list. */
public final class ItemGroups {
    private ItemGroups() {}

    /** @param key what the group is known by when the player turns it off, a valid path */
    public record Group(String key, String name, List<String> ids) {}

    /** The words at the end or, failing that, at the start of a name that the most of the names have, at least {@code least}; null without any. */
    static String shared(List<String> names, int least) {
        Map<String, Integer> ends = new LinkedHashMap<>(), starts = new LinkedHashMap<>();
        for (String name : names) {
            String[] words = name.trim().split("\\s+");
            for (int i = 1; i <= words.length; i++) {
                ends.merge(join(words, words.length - i, words.length), 1, Integer::sum);
                starts.merge(join(words, 0, i), 1, Integer::sum);
            }
        }
        String end = most(ends, least), start = most(starts, least);
        if (end == null || start == null) return end != null ? end : start;
        return starts.get(start) > ends.get(end) ? start : end;
    }

    private static String join(String[] words, int from, int to) {
        return String.join(" ", java.util.Arrays.asList(words).subList(from, to));
    }

    /** The most frequent, of equals the longest; a word of one or two letters says nothing. */
    private static String most(Map<String, Integer> counts, int least) {
        String best = null;
        for (var e : counts.entrySet()) {
            if (e.getValue() < least || letters(e.getKey()) < 3) continue;
            int more = best == null ? 1 : e.getValue() - counts.get(best);
            if (more > 0 || more == 0 && e.getKey().length() > best.length()) best = e.getKey();
        }
        return best;
    }

    private static long letters(String s) {
        return s.codePoints().filter(Character::isLetter).map(c -> Character.isIdeographic(c) ? 3 : 1).sum();
    }

    /** A name for a group that was given none: what most of its names share, else the first of them. */
    public static String nameOf(List<String> names) {
        String shared = shared(names, Math.max(2, (names.size() + 1) / 2));
        return shared != null ? shared : names.get(0);
    }

    /** A name without the marks that joined it to the rest: {@code Cable Facade -}. */
    public static String title(String name) {
        String title = name.replaceAll("\u00a7.", "").replaceAll("^[\\s:,\\-(\\[]+|[\\s:,\\-(\\[]+$", "");
        // the end of a bracket whose start is not in the name: "(Resonant)"
        while (title.endsWith(")") && title.indexOf('(') < 0 || title.endsWith("]") && title.indexOf('[') < 0) title = title.substring(0, title.length() - 1);
        return title;
    }
}
