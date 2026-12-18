package org.kylepitcock.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Data generation classes that run-time code of the mod set builds, over every legacy 1.20.1 jar of the set (nested jars included), with their super
 * classes and interfaces: {@link Datagen1201} keeps them instead of shelling them. A jar's own run-time constructions are found in its translation; this is
 * for the classes of a jar that ANOTHER jar's run-time code needs (GTCEu's {@code RuntimeBlockStateProvider} extends its nested Registrate's
 * {@code RegistrateBlockstateProvider}, and JarJar may load the Registrate copy nested in another mod).
 *
 * <p>Each jar contributes facts ({@link Datagen1201#facts}): {@code N <class>} for a provider its run-time code builds, {@code S <class> <supertypes...>} for each
 * of its data generation classes. A translation asks {@link #keep} per data generation class of its jar: a recorded question ({@code runtime-provider}) of
 * the jar's dependency file, so a cached translation is reused only while the answer holds.
 */
public final class RuntimeProviders1201 {
    private RuntimeProviders1201() {}

    /** The mod set's answer: the kept classes, and every data generation class of the set (an {@code S} fact). */
    public record Index(Set<String> kept, Set<String> candidates) {}

    private static volatile Supplier<Index> index;

    /** The mod set's index (built lazily from every jar's facts); null leaves every provider shelled unless its own jar builds it. */
    public static void setIndex(Supplier<Index> set) {
        index = set;
    }

    /**
     * Whether a class of another jar is a shell in its own translation: a data generation class there that the mod set does not keep. For the kept-code
     * report only ({@link KeptCheck1201}), not recorded as a dependency.
     */
    static boolean shellElsewhere(String name) {
        Supplier<Index> s = index;
        if (s == null) return false;
        Index i = s.get();
        return i != null && i.candidates().contains(name) && !i.kept().contains(name);
    }

    /** Whether the mod set keeps this data generation class (recorded as a dependency of the translation that asks). */
    static boolean keep(String name) {
        boolean kept = known(name);
        if (TranslationDeps.active()) TranslationDeps.record("runtime-provider", name, () -> String.valueOf(kept));
        return kept;
    }

    private static boolean known(String name) {
        Supplier<Index> s = index;
        if (s == null) return false;
        Index i = s.get();
        return i != null && i.kept().contains(name);
    }

    /** The current answer to a recorded {@code runtime-provider} question. */
    public static String answer(String name) {
        return String.valueOf(known(name));
    }

    /** The data generation classes of the set (the {@code S} facts). */
    public static Set<String> candidates(Collection<List<String>> factsPerJar) {
        Set<String> out = new HashSet<>();
        for (List<String> facts : factsPerJar) for (String line : facts) if (line.startsWith("S ")) out.add(line.split(" ")[1]);
        return out;
    }

    /** The classes to keep: every {@code N} class, and the supertypes reachable from it through the {@code S} facts of all jars. */
    public static Set<String> closure(Collection<List<String>> factsPerJar) {
        Map<String, List<String>> supers = new HashMap<>();
        ArrayDeque<String> todo = new ArrayDeque<>();
        for (List<String> facts : factsPerJar) {
            for (String line : facts) {
                String[] f = line.split(" ");
                if (f.length >= 2 && f[0].equals("N")) todo.add(f[1]);
                else if (f.length >= 2 && f[0].equals("S")) supers.computeIfAbsent(f[1], k -> new java.util.ArrayList<>()).addAll(List.of(f).subList(2, f.length));
            }
        }
        Set<String> out = new HashSet<>();
        while (!todo.isEmpty()) {
            String c = todo.poll();
            if (!out.add(c)) continue;
            todo.addAll(supers.getOrDefault(c, List.of()));
        }
        return out;
    }
}
