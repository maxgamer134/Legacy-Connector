package org.kylebeep.legacyconnector.loader.transform;

import java.lang.ref.WeakReference;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;

/**
 * The names a translation of a hosted jar needs of the other jars of its set, beside looking their classes up: built once per set (each jar walked every
 * class of the set for them), and asked by name, so that a translation whose questions are recorded ({@link TranslationDeps}) says which it used. A question
 * is answered for a later launch by {@link #answer}, from that launch's set.
 */
final class SetView {
    static final String NAME = "set-name", KNOWN = "set-known", BARE = "set-bare", MOVED = "set-moved", SUPERS = "set-supers",
            DECLARES = "set-declares", ORIGINAL = "set-original";

    private final Map<String, ClassInfo> all;
    /** The classes' names in their own jars. */
    private final Set<String> names = new HashSet<>();
    /** Those and the names they have after translation. */
    private final Set<String> known = new HashSet<>();
    private final List<String> bare = new ArrayList<>();
    private final List<String[]> moved = new ArrayList<>();
    private final Map<String, String[]> supers = new HashMap<>();
    private final Map<String, ClassInfo> byOriginal = new HashMap<>();
    private final Map<String, List<ClassInfo>> declares = new ConcurrentHashMap<>();
    private final Map<String, String> digests = new ConcurrentHashMap<>();

    private SetView(Map<String, ClassInfo> all) {
        this.all = all;
        known.addAll(all.keySet());
        for (ClassInfo c : new TreeMap<>(all).values()) { // in a fixed order: two classes can share a name before translation
            String original = c.originalName != null ? c.originalName : c.name;
            names.add(original);
            byOriginal.put(original, c);
            known.add(original);
            if (c.name.indexOf('/') < 0) bare.add(c.name);
            if (c.originalName != null && (c.originalName.indexOf('/') < 0 || c.name.startsWith("legacyconnector_extra/"))) moved.add(new String[] {c.originalName, c.name});
            if (c.originalSupers != null) supers.put(original, c.originalSupers);
        }
    }

    private static final List<WeakReference<SetView>> BUILT = new ArrayList<>();

    /** The view of a set's classes; the last few are kept while their set is in use. */
    static synchronized SetView of(Map<String, ClassInfo> peers) {
        Map<String, ClassInfo> set = TranslationDeps.unrecorded(peers);
        BUILT.removeIf(r -> r.get() == null);
        for (WeakReference<SetView> r : BUILT) {
            SetView v = r.get();
            // a map that grew since is another set
            if (v != null && v.all == set && v.size == set.size()) return v;
        }
        SetView v = new SetView(set);
        v.size = set.size();
        BUILT.add(new WeakReference<>(v));
        return v;
    }

    private int size;

    Set<String> names() {
        return TranslationDeps.asked(NAME, names);
    }

    Set<String> known() {
        return TranslationDeps.asked(KNOWN, known);
    }

    /** The classes without a package. */
    List<String> bare() {
        TranslationDeps.record(BARE, "", () -> answer(BARE, ""));
        return Collections.unmodifiableList(bare);
    }

    /** {@code {name in the jar, name after translation}} of the classes that moved into a package of their jar's own: those without a package, or in the game's. */
    List<String[]> moved() {
        TranslationDeps.record(MOVED, "", () -> answer(MOVED, ""));
        return Collections.unmodifiableList(moved);
    }

    /** {@code own} over the supertypes ({@code [super, interfaces...]}, names of the jar) of the set's classes. */
    Map<String, String[]> supers(Map<String, String[]> own) {
        return new AbstractMap<>() {
            private String[] ofSet(Object key) {
                if (!(key instanceof String name)) return null;
                TranslationDeps.record(SUPERS, name, () -> answer(SUPERS, name));
                return supers.get(name);
            }

            @Override
            public String[] get(Object key) {
                String[] mine = own.get(key);
                return mine != null ? mine : ofSet(key);
            }

            @Override
            public boolean containsKey(Object key) {
                return own.containsKey(key) || ofSet(key) != null;
            }

            @Override
            public Set<Entry<String, String[]>> entrySet() {
                TranslationDeps.readWhole("supertypes of the set's classes iterated");
                Map<String, String[]> both = new HashMap<>(supers);
                both.putAll(own);
                return both.entrySet();
            }
        };
    }

    /** The class that has this name in its own jar, or null. */
    ClassInfo byOriginal(String name) {
        TranslationDeps.record(ORIGINAL, name, () -> answer(ORIGINAL, name));
        return byOriginal.get(name);
    }

    /** The set's classes that declare this method themselves. */
    List<ClassInfo> declaring(String nameAndDesc) {
        TranslationDeps.record(DECLARES, nameAndDesc, () -> answer(DECLARES, nameAndDesc));
        return declarers(nameAndDesc);
    }

    private List<ClassInfo> declarers(String nameAndDesc) {
        List<ClassInfo> found = declares.get(nameAndDesc);
        if (found == null) {
            found = new ArrayList<>();
            for (ClassInfo c : all.values()) if (c.methods.containsKey(nameAndDesc)) found.add(c);
            found.sort(java.util.Comparator.comparing((ClassInfo c) -> c.name));
            declares.put(nameAndDesc, found);
        }
        return found;
    }

    /** What this set answers; null for a kind that is not about its classes. */
    String answer(String kind, String question) {
        return switch (kind) {
            case NAME -> String.valueOf(names.contains(question));
            case KNOWN -> String.valueOf(known.contains(question));
            case BARE -> digest(bare);
            case MOVED -> digest(moved.stream().map(p -> p[0] + ">" + p[1]).toList());
            case SUPERS -> supers.get(question) == null ? "-" : String.join(",", java.util.Arrays.stream(supers.get(question)).map(String::valueOf).toList());
            case ORIGINAL -> byOriginal.get(question) == null ? "-" : digest(byOriginal.get(question));
            case DECLARES -> digest(declarers(question).stream().map(c -> c.name).toList());
            case "peer" -> {
                ClassInfo c = all.get(question);
                yield c == null ? "-" : digests.computeIfAbsent(question, k -> digest(c));
            }
            default -> null;
        };
    }

    private static String digest(List<String> names) {
        return names.isEmpty() ? "-" : TranslationDeps.digest(String.join(",", names));
    }

    /** Everything a translation can see of another jar's class. */
    static String digest(ClassInfo c) {
        StringBuilder s = new StringBuilder(256);
        s.append(c.name).append('|').append(c.superName).append('|').append(c.interfaces).append('|').append(c.access).append('|').append(new TreeMap<>(c.methods)).append('|')
                .append(new TreeMap<>(c.fields)).append('|').append(c.originalName).append('|').append(java.util.Arrays.toString(c.originalSupers));
        // what only the in-place versions' scans fill in; named, so that an empty one is not taken for its neighbour
        if (!c.staticStandIns.isEmpty()) s.append("|static=").append(new TreeMap<>(c.staticStandIns));
        if (!c.instanceStandIns.isEmpty()) s.append("|instance=").append(new TreeMap<>(c.instanceStandIns));
        if (!c.reshapedInvokers.isEmpty()) s.append("|reshaped=").append(new TreeMap<>(c.reshapedInvokers));
        if (!c.retypedAccessors.isEmpty()) s.append("|retyped=").append(new TreeMap<>(c.retypedAccessors));
        if (!c.renamedAccessors.isEmpty()) s.append("|renamed=").append(new TreeMap<>(c.renamedAccessors));
        if (c.accessorsGone) s.append("|gone");
        if (!c.selfCallRenamed.isEmpty()) s.append("|selfCalls=").append(new java.util.TreeSet<>(c.selfCallRenamed));
        if (!c.selfCallUndecided.isEmpty()) s.append("|selfCallsUndecided=").append(new TreeMap<>(c.selfCallUndecided));
        if (!c.selfCallBelow.isEmpty()) s.append("|selfCallsBelow=").append(new TreeMap<>(c.selfCallBelow));
        if (c.selfCallGame != null) s.append("|selfCallsGame=").append(c.selfCallGame).append(new java.util.TreeSet<>(c.selfCallDeclares));
        if (!c.mixinTargets.isEmpty()) s.append("|targets=").append(c.mixinTargets);
        if (!c.mixinMethods.isEmpty()) s.append("|mixinMethods=").append(new java.util.TreeSet<>(c.mixinMethods));
        if (!c.mixinInterfaces.isEmpty()) s.append("|mixinInterfaces=").append(c.mixinInterfaces);
        if (!c.defaultMethods.isEmpty()) s.append("|defaults=").append(new java.util.TreeSet<>(c.defaultMethods));
        if (!c.interfaceMethods.isEmpty()) s.append("|interfaceMethods=").append(new java.util.TreeSet<>(c.interfaceMethods));
        if (!c.asked.isEmpty()) s.append("|asked=").append(new TreeMap<>(c.asked));
        return TranslationDeps.digest(s.toString());
    }
}
