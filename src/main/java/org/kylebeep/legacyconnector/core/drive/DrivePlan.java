package org.kylebeep.legacyconnector.core.drive;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * What the driver uses and in which order. No game types. Fair shares: the next subject is always of the mod that has had the least so far, and in that
 * mod of the kind that has had the least, so a run that is cut off has covered every mod and kind alike. One subject of every class comes first (a
 * second block of the same class runs nothing new), those with the most methods not tried first. The order depends on nothing but the subjects, so
 * two runs can be compared.
 */
public final class DrivePlan {
    /** The kinds, with what one of them costs, in ticks of one of the driver's places. */
    public enum Kind {
        BLOCK(120), ITEM(60), ENTITY(160), EFFECT(45), ENCHANTMENT(30), COMMAND(2), ADVANCEMENT(1), FEATURE(2), PLAYER(200);

        public final int cost;

        Kind(int cost) {
            this.cost = cost;
        }
    }

    /** One thing of a mod: {@code classKey} names its class, {@code untried} how many marked methods of that class have not run yet. */
    public record Subject(String mod, Kind kind, String id, String classKey, int untried) {}

    private static final Comparator<Subject> ORDER = Comparator.<Subject>comparingInt(s -> -s.untried()).thenComparing(Subject::kind)
            .thenComparing(Subject::id);

    /** Per mod and kind: the first of every class, then the rest. */
    private final Map<String, Map<Kind, Deque<Subject>>> queues = new TreeMap<>();
    private final Map<String, Long> spent = new TreeMap<>();
    private final Map<String, Map<Kind, Long>> spentByKind = new TreeMap<>();
    private final Map<String, Integer> total = new TreeMap<>();
    private final Set<Subject> firstOfClass = new HashSet<>();

    public DrivePlan(List<Subject> subjects) {
        Map<String, List<Subject>> byMod = new TreeMap<>();
        for (Subject s : subjects) byMod.computeIfAbsent(s.mod(), k -> new ArrayList<>()).add(s);
        byMod.forEach((mod, list) -> {
            list.sort(ORDER);
            Set<String> seen = new HashSet<>();
            List<Subject> again = new ArrayList<>();
            Map<Kind, Deque<Subject>> kinds = new EnumMap<>(Kind.class);
            for (Subject s : list) {
                if (seen.add(s.kind() + " " + s.classKey())) {
                    firstOfClass.add(s);
                    kinds.computeIfAbsent(s.kind(), k -> new ArrayDeque<>()).add(s);
                } else again.add(s);
            }
            for (Subject s : again) kinds.computeIfAbsent(s.kind(), k -> new ArrayDeque<>()).add(s);
            queues.put(mod, kinds);
            spent.put(mod, 0L);
            spentByKind.put(mod, new EnumMap<>(Kind.class));
            total.put(mod, list.size());
        });
    }

    /** The next subject, or null when nothing is left. */
    public Subject next() {
        String best = null;
        for (var e : queues.entrySet()) {
            if (!e.getValue().isEmpty() && (best == null || spent.get(e.getKey()) < spent.get(best))) best = e.getKey();
        }
        if (best == null) return null;
        Map<Kind, Long> kindSpent = spentByKind.get(best);
        // a class not yet seen before a second one of any; then the kind that has had least; then the subject with most to try
        Comparator<Deque<Subject>> first = Comparator.<Deque<Subject>>comparingInt(q -> firstOfClass.contains(q.peek()) ? 0 : 1)
                .thenComparingLong(q -> kindSpent.getOrDefault(q.peek().kind(), 0L)).thenComparing(Deque::peek, ORDER);
        Map<Kind, Deque<Subject>> kinds = queues.get(best);
        Subject s = kinds.values().stream().min(first).orElseThrow().poll();
        if (kinds.get(s.kind()).isEmpty()) kinds.remove(s.kind());
        spent.merge(best, (long) s.kind().cost, Long::sum);
        kindSpent.merge(s.kind(), (long) s.kind().cost, Long::sum);
        return s;
    }

    /** Whether this is the one of its class that comes first; a further one of it is driven briefly. */
    public boolean firstOfItsClass(Subject s) {
        return firstOfClass.contains(s);
    }

    public int left() {
        return queues.values().stream().flatMap(k -> k.values().stream()).mapToInt(Deque::size).sum();
    }

    /** One line per mod with something not reached. */
    public List<String> notReached() {
        List<String> out = new ArrayList<>();
        queues.forEach((mod, byKind) -> {
            if (byKind.isEmpty()) return;
            Map<Kind, Integer> kinds = new EnumMap<>(Kind.class);
            byKind.forEach((kind, queue) -> kinds.put(kind, queue.size()));
            out.add(mod + ": " + kinds.values().stream().mapToInt(Integer::intValue).sum() + " of " + total.get(mod) + " not reached " + kinds);
        });
        return out;
    }
}
