package org.kylebeep.legacyconnector.core.degraded;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.kylebeep.legacyconnector.core.degraded.Degraded.Called;

/**
 * The part of the report a player reads first: which old API that the layer has not finished did each mod call while a world was played. Made
 * from the counts per {@link LedgerStage}; the whole list with every stack is in {@link Degraded#FILE}.
 *
 * <p>Holds names of mods, classes and methods and nothing else. No line below the heading starts in the first column: the tools that read the
 * jars of the report take such a line for the end of a jar, or for the next one.
 */
public final class UnfinishedCalls {
    /** The heading; the tools and {@code LegacyProblems.writeReport} look for this text. */
    public static final String SECTION = "Unfinished API called while playing";

    private UnfinishedCalls() {}

    /** The section of {@code logs/legacyconnector-report.txt}. */
    public static List<String> reportLines() {
        return lines(20, 10, UnfinishedMarks.NONE);
    }

    /** With a line per mod that says how many of the members its jar refers to were called at all. */
    public static List<String> reportLines(UnfinishedMarks marks) {
        return lines(20, 10, marks);
    }

    /** The shorter one of the bundle's {@code summary.txt}. */
    public static List<String> summaryLines() {
        return lines(8, 5, UnfinishedMarks.NONE);
    }

    private static final class Mod {
        final String owner;
        final TreeMap<String, long[]> calls = new TreeMap<>();
        final Map<String, String> callers = new TreeMap<>();
        long total;

        Mod(String owner) {
            this.owner = owner;
        }
    }

    /** At most {@code maxMods} mods with {@code perMod} members each, the most called first. The ledgers are flushed by the caller. */
    static List<String> lines(int maxMods, int perMod, UnfinishedMarks marks) {
        TreeMap<String, Mod> byOwner = new TreeMap<>();
        Map<String, Long> rest = Degraded.unfinishedRest();
        for (Called c : Degraded.unfinished()) {
            if (c.playing() <= 0) continue;
            if (c.key().equals(Ledgers.OVERFLOW_KEY)) {
                rest.merge(c.owner(), c.playing(), Long::sum);
                continue;
            }
            Mod m = byOwner.computeIfAbsent(c.owner(), Mod::new);
            long[] n = m.calls.computeIfAbsent(c.key(), k -> new long[2]);
            n[0] += c.playing();
            n[1] += c.other();
            m.total += c.playing();
            String caller = caller(c.stack());
            if (caller != null) m.callers.putIfAbsent(c.key(), caller);
        }
        rest.forEach((owner, n) -> byOwner.computeIfAbsent(owner, Mod::new).total += n);

        List<String> out = new ArrayList<>();
        out.add(SECTION + " (written " + LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS) + ")");
        out.add("  Old mods use parts of old Minecraft and Forge that Legacy Connector has not finished. These are the ones they called while a world was open to play.");
        out.add("  A call does not prove a visible fault: often the mod gets by without what it asked for. Look here when something of that mod looks or works wrong.");
        if (!LedgerSwitches.enabled(Degraded.Ledger.CENSUS)) out.add("  Not everything is counted: diag.census is switched off in config/legacyconnector.properties.");
        if (byOwner.isEmpty()) {
            out.add(LedgerStage.played() ? "  No such call was seen." : "  No world was played yet when this was written.");
            return out;
        }
        List<Mod> mods = new ArrayList<>(byOwner.values());
        mods.sort(Comparator.<Mod>comparingLong(m -> -m.total).thenComparing(m -> m.owner));
        for (Mod m : mods.subList(0, Math.min(maxMods, mods.size()))) {
            out.add("  " + name(m.owner) + ": " + times(m.total) + ", " + m.calls.size() + (rest.containsKey(m.owner) ? " or more" : "") + " different");
            List<Map.Entry<String, long[]>> sorted = new ArrayList<>(m.calls.entrySet());
            sorted.sort(Comparator.<Map.Entry<String, long[]>>comparingLong(e -> -e.getValue()[0]).thenComparing(Map.Entry::getKey));
            for (var e : sorted.subList(0, Math.min(perMod, sorted.size()))) {
                String from = m.callers.get(e.getKey());
                out.add("    " + e.getValue()[0] + " x " + readable(e.getKey()) + (e.getValue()[1] > 0 ? ", and " + e.getValue()[1] + " x at other times" : "")
                        + (from == null ? "" : "; first from " + from));
            }
            if (sorted.size() > perMod) out.add("    and " + (sorted.size() - perMod) + " more");
            if (rest.containsKey(m.owner)) out.add("    and " + times(rest.get(m.owner)) + " of others past the limit, whose names were not kept");
            String all = marks.summary(m.owner);
            if (all != null) out.add("    " + all);
        }
        if (mods.size() > maxMods) out.add("  and " + (mods.size() - maxMods) + " more mods");
        out.add("  The whole list is in logs/" + Degraded.FILE + ". When several mods call the same thing, the counts per mod are approximate.");
        return out;
    }

    private static String times(long n) {
        return n + (n == 1 ? " call" : " calls");
    }

    private static String name(String owner) {
        return owner.equals(Degraded.OTHER) || owner.equals("?") ? "(mod not known)" : owner;
    }

    /** The first class of the stack that is a mod's or a library's, not the game's or the layer's; null when there is none. */
    static String caller(String stack) {
        for (String line : stack.split("\n")) {
            String f = line.strip();
            if (!f.startsWith("at ")) continue;
            f = f.substring(3);
            if (f.startsWith("legacyconnector") || f.startsWith("org.kylebeep.legacyconnector.") || f.startsWith("net.minecraft.") || f.startsWith("com.mojang.")
                    || f.startsWith("net.neoforged.") || f.startsWith("java.") || f.startsWith("jdk.") || f.startsWith("sun.")) continue;
            return f;
        }
        return null;
    }

    /**
     * {@code net.minecraft.world.World.getFoo(Lnet/minecraft/block/Block;I)V} as {@code World.getFoo(Block, int)}: what a reader can look for. Text
     * that is not a member with a descriptor comes back as it is.
     */
    static String readable(String key) {
        int paren = key.indexOf('(');
        int dot = paren < 0 ? -1 : key.lastIndexOf('.', paren);
        if (dot <= 0) return key;
        String owner = key.substring(0, dot), member = key.substring(dot + 1, paren);
        List<String> args = arguments(key, paren + 1);
        if (args == null) return key;
        return simple(owner) + "." + member + "(" + String.join(", ", args) + ")";
    }

    private static List<String> arguments(String key, int i) {
        List<String> out = new ArrayList<>();
        while (i < key.length() && key.charAt(i) != ')') {
            int dims = 0;
            while (i < key.length() && key.charAt(i) == '[') {
                dims++;
                i++;
            }
            if (i >= key.length()) return null;
            String type;
            if (key.charAt(i) == 'L') {
                int end = key.indexOf(';', i);
                if (end < 0) return null;
                type = simple(key.substring(i + 1, end));
                i = end + 1;
            } else {
                type = switch (key.charAt(i++)) {
                    case 'Z' -> "boolean";
                    case 'B' -> "byte";
                    case 'C' -> "char";
                    case 'S' -> "short";
                    case 'I' -> "int";
                    case 'J' -> "long";
                    case 'F' -> "float";
                    case 'D' -> "double";
                    default -> null;
                };
                if (type == null) return null;
            }
            out.add(type + "[]".repeat(dims));
        }
        return i < key.length() ? out : null;
    }

    private static String simple(String className) {
        return className.substring(Math.max(className.lastIndexOf('.'), className.lastIndexOf('/')) + 1).replace('$', '.');
    }
}
