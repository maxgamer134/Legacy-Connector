package org.kylebeep.legacyconnector.client.gl;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** The driver's messages, each once with a count: messages that differ only in a number (an object's name, a size) are one. Any thread. */
final class GlMessages {
    static final int MAX = 400, PLACES = 4;
    /** The caller is looked up for the first calls of a message and then now and then: a stack walk costs more than the message. */
    private static final int WALK_FIRST = 16, WALK_EVERY = 512;
    private static final Pattern NUMBER = Pattern.compile("(?<![\\w.])\\d+(?:\\.\\d+)?(?![\\w])");

    /** Where a message came from: the mod and the Java calls that led to it. */
    record Place(String mod, List<String> stack) {}

    private static final class Entry {
        final String severity, type, text;
        final List<Place> places = new ArrayList<>();
        long count;

        Entry(String severity, String type, String text) {
            this.severity = severity;
            this.type = type;
            this.text = text;
        }

        /** The game's own calls are listed once; a mod's second place is worth a line of its own. */
        boolean knows(Place p) {
            for (Place o : places) if (o.mod().equals(p.mod()) && (p.mod().equals(GlCaller.GAME) || o.stack().equals(p.stack()))) return true;
            return false;
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private long more;
    private int changes;

    static String withoutNumbers(String text) {
        return NUMBER.matcher(text).replaceAll("#");
    }

    /** Counts the message; {@code caller} is asked only when its answer is wanted. True for a message of a new kind. */
    boolean add(String severity, String type, String text, java.util.function.Supplier<Place> caller) {
        String clean = text.strip();
        String key = severity + '|' + type + '|' + withoutNumbers(clean);
        Entry e;
        boolean first;
        synchronized (this) {
            changes++;
            e = entries.get(key);
            first = e == null;
            if (first) {
                if (entries.size() >= MAX) {
                    more++;
                    return false;
                }
                entries.put(key, e = new Entry(severity, type, clean));
            }
            e.count++;
            if (e.places.size() >= PLACES || e.count > WALK_FIRST && e.count % WALK_EVERY != 0) return first;
        }
        Place p = caller.get();
        synchronized (this) {
            if (p != null && e.places.size() < PLACES && !e.knows(p)) e.places.add(p);
        }
        return first;
    }

    synchronized int changes() {
        return changes;
    }

    synchronized int size() {
        return entries.size();
    }

    private static int rank(Entry e) {
        int severity = switch (e.severity) {
            case "HIGH" -> 0;
            case "MEDIUM" -> 1;
            case "LOW" -> 2;
            default -> 3;
        };
        return severity * 2 + (e.type.equals("ERROR") ? 0 : 1);
    }

    /** The gravest first, then the most frequent. */
    synchronized String text() {
        StringBuilder b = new StringBuilder();
        List<Entry> sorted = new ArrayList<>(entries.values());
        sorted.sort(Comparator.comparingInt(GlMessages::rank).thenComparing(e -> -e.count));
        for (Entry e : sorted) {
            b.append('\n').append(e.severity).append(' ').append(e.type).append(", ").append(e.count).append(e.count == 1 ? " time: " : " times: ")
                    .append(e.text.replaceAll("\\R", "\n    ")).append('\n');
            for (Place p : e.places) {
                b.append("  mod: ").append(p.mod()).append('\n');
                for (String s : p.stack()) b.append("    at ").append(s).append('\n');
            }
        }
        if (more > 0) b.append('\n').append(more).append(" messages of further kinds are not listed (").append(MAX).append(" kinds at most)\n");
        return b.toString();
    }
}
