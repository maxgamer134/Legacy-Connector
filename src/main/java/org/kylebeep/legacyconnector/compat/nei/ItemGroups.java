package org.kylebeep.legacyconnector.compat.nei;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * What of the old mods' items belongs together in a recipe viewer's list, by the rules the later NEI's packs group theirs: the many stacks of one item
 * that differ in what they hold (facades, tools of many materials), a form of many materials in the ore dictionary (gears, dense plates), the
 * kinds of one item that share a part of their name (sixteen colours of candle).
 */
public final class ItemGroups {
    /** Fewer stay as they are: a row of the list is no clutter. */
    static final int LEAST = 5;

    private ItemGroups() {}

    /**
     * An item id of the list.
     *
     * @param old   the old item it is a kind of, null for an item of no old mod
     * @param names the names of its stacks
     * @param ores  its ore dictionary names
     */
    public record Entry(String id, Object old, List<String> names, Set<String> ores) {}

    /** @param key what the group is known by when the player turns it off, a valid path */
    public record Group(String key, String name, List<String> ids) {}

    /** The items whose stacks alone are many. */
    public static List<Group> stacks(Collection<Entry> entries, Set<String> taken) {
        List<Group> out = new ArrayList<>();
        for (Entry e : entries) {
            if (e.old == null || e.names.size() < LEAST || !taken.add(e.id)) continue;
            String shared = shared(e.names, e.names.size());
            out.add(new Group("item/" + path(e.id), shared != null ? shared : e.names.get(0), List.of(e.id)));
        }
        return out;
    }

    /** The forms that many materials have. */
    public static List<Group> forms(Collection<Entry> entries, Set<String> taken) {
        Set<String> ores = new LinkedHashSet<>();
        for (Entry e : entries) ores.addAll(e.ores);
        Map<String, String> formOf = formsOf(ores);
        Map<String, List<Entry>> byForm = new TreeMap<>();
        for (Entry e : entries) {
            if (taken.contains(e.id)) continue;
            // the most exact of its forms: a small dust is no dust
            String form = null;
            for (String ore : e.ores) {
                String f = formOf.get(ore);
                if (f != null && (form == null || f.length() > form.length() || f.length() == form.length() && f.compareTo(form) < 0)) form = f;
            }
            if (form != null) byForm.computeIfAbsent(form, k -> new ArrayList<>()).add(e);
        }
        List<Group> out = new ArrayList<>();
        byForm.forEach((form, members) -> {
            if (members.size() < LEAST || members.stream().allMatch(e -> e.old == null)) return;
            List<String> ids = members.stream().map(Entry::id).toList();
            taken.addAll(ids);
            out.add(new Group("form/" + path(form), words(form), ids));
        });
        return out;
    }

    /**
     * The form of each ore name that is a form and a material: {@code dustSmallIron} is {@code dustSmall} when {@code Iron} is a material, one that at least
     * two of the plain forms (a word in small letters) have. Names of forms with few materials are left out.
     */
    static Map<String, String> formsOf(Collection<String> ores) {
        Map<String, Set<String>> plain = new HashMap<>();
        for (String ore : ores) {
            int at = nextWord(ore, 0);
            if (at > 0) plain.computeIfAbsent(ore.substring(at), k -> new HashSet<>()).add(ore.substring(0, at));
        }
        Map<String, String> out = new LinkedHashMap<>();
        Map<String, Integer> count = new HashMap<>();
        for (String ore : ores) {
            for (int at = nextWord(ore, 0); at > 0; at = nextWord(ore, at)) {
                if (plain.getOrDefault(ore.substring(at), Set.of()).size() < 2) continue;
                out.put(ore, ore.substring(0, at));
                count.merge(ore.substring(0, at), 1, Integer::sum);
                break;
            }
        }
        out.values().removeIf(form -> count.get(form) < LEAST);
        return out;
    }

    /** Where the next capital letter after {@code from} is, -1 without one. */
    private static int nextWord(String s, int from) {
        for (int i = from + 1; i < s.length(); i++) if (Character.isUpperCase(s.charAt(i))) return i;
        return -1;
    }

    /** The kinds of one item that share the end or the start of their name. */
    public static List<Group> kinds(Collection<Entry> entries, Set<String> taken) {
        Map<Object, List<Entry>> byItem = new java.util.IdentityHashMap<>();
        List<Object> order = new ArrayList<>();
        for (Entry e : entries) {
            if (e.old == null || e.names.isEmpty() || taken.contains(e.id)) continue;
            byItem.computeIfAbsent(e.old, k -> {
                order.add(k);
                return new ArrayList<>();
            }).add(e);
        }
        List<Group> out = new ArrayList<>();
        for (Object item : order) {
            List<Entry> left = new ArrayList<>(byItem.get(item));
            String first = left.get(0).id;
            while (left.size() >= LEAST) {
                String shared = shared(left.stream().map(e -> e.names.get(0)).toList(), LEAST);
                if (shared == null) break;
                List<String> ids = new ArrayList<>();
                left.removeIf(e -> has(e.names.get(0), shared) && ids.add(e.id));
                taken.addAll(ids);
                out.add(new Group("kinds/" + path(first) + "/" + path(shared), shared, ids));
            }
        }
        return out;
    }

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

    private static boolean has(String name, String shared) {
        String n = " " + String.join(" ", name.trim().split("\\s+")) + " ";
        return n.endsWith(" " + shared + " ") || n.startsWith(" " + shared + " ");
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

    /** {@code plateDense} as {@code Plate Dense}; a form that names its mod ({@code mod:machine}) without it. */
    static String words(String form) {
        String spaced = form.substring(form.lastIndexOf(':', form.length() - 2) + 1).replaceAll("(?<=[a-z])(?=[A-Z0-9])", " ").replace('_', ' ');
        return spaced.substring(0, 1).toUpperCase(Locale.ROOT) + spaced.substring(1);
    }

    /** A part of a resource path that is the same for the same text; one with other letters keeps a number for them. */
    static String path(String text) {
        String plain = text.toLowerCase(Locale.ROOT).replace(':', '/').replaceAll("[^a-z0-9/._-]+", "_");
        return text.chars().allMatch(c -> c < 128) ? plain : plain + Integer.toHexString(text.hashCode());
    }
}
