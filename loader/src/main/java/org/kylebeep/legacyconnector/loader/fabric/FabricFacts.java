package org.kylebeep.legacyconnector.loader.fabric;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.transform.PeerMixins;
import org.kylebeep.legacyconnector.loader.transform.TranslationDeps;

/**
 * What the translation of one jar may ask about another one (or about the installed native mods), short enough to read at every launch: the classes with a
 * stamp, and the methods its mixins add per target class. A cached translation is used again when its questions ({@link TranslationDeps}) still get the
 * same answers, which this gives without opening the jars.
 */
final class FabricFacts {
    private static final String HEADER = "legacyconnector fabric facts 3";
    final Map<String, String> classes = new TreeMap<>();
    /** Per target class: {@code mixin=method,method...}, what each mixin class adds. */
    final Map<String, TreeSet<String>> added = new TreeMap<>();

    /** @param stamp what stands for the content of every class (the jar's digest), or null: each class stands for itself */
    static FabricFacts of(Collection<ClassInfo> infos, String stamp) {
        FabricFacts f = new FabricFacts();
        for (ClassInfo c : infos) {
            f.classes.put(c.name, stamp != null ? stamp : TranslationDeps.digest(content(c)));
            if (!c.mixinMethods.isEmpty()) for (String t : c.mixinTargets) f.added.computeIfAbsent(t, k -> new TreeSet<>()).add(c.name + "=" + String.join(",", new TreeSet<>(c.mixinMethods)));
        }
        return f;
    }

    /** All a translation can see of a class. */
    private static String content(ClassInfo c) {
        return c.access + " " + c.superName + c.interfaces + new TreeMap<>(c.methods) + new TreeMap<>(c.fields) + java.util.Arrays.toString(c.originalSupers) + c.originalName
                + new TreeMap<>(c.staticStandIns) + new TreeMap<>(c.instanceStandIns) + new TreeMap<>(c.reshapedInvokers) + new TreeMap<>(c.retypedAccessors) + c.accessorsGone + new TreeMap<>(c.renamedAccessors)
                + new TreeSet<>(c.selfCallRenamed) + new TreeMap<>(c.selfCallUndecided) + new TreeMap<>(c.selfCallBelow) + c.selfCallGame + new TreeSet<>(c.selfCallDeclares)
                + c.mixinTargets + new TreeSet<>(c.mixinMethods) + new TreeSet<>(c.defaultMethods);
    }

    /** Null when there is no such file or it is not whole. */
    static FabricFacts read(Path file) {
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            if (lines.size() < 2 || !lines.get(0).equals(HEADER) || !lines.get(lines.size() - 1).equals("end")) return null;
            FabricFacts f = new FabricFacts();
            for (String l : lines.subList(1, lines.size() - 1)) {
                String[] p = l.split("\t");
                if (p.length != 3) return null;
                if (p[0].equals("c")) f.classes.put(p[1], p[2]);
                else f.added.computeIfAbsent(p[1], k -> new TreeSet<>()).add(p[2]);
            }
            return f;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    void write(Path file) throws IOException {
        List<String> lines = new ArrayList<>(List.of(HEADER));
        classes.forEach((k, v) -> lines.add("c\t" + k + "\t" + v));
        added.forEach((k, v) -> v.forEach(m -> lines.add("a\t" + k + "\t" + m)));
        lines.add("end");
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    /** {@code peer} and {@code mixin-adds} answers of a whole set; null for another kind of question. */
    static String answer(Collection<FabricFacts> set, String kind, String question) {
        // in the order of the set: it decides which copy of a class counts
        Set<String> out = new java.util.LinkedHashSet<>();
        switch (kind) {
            case "peer" -> set.forEach(f -> {
                if (f.classes.containsKey(question)) out.add(f.classes.get(question));
            });
            case "mixin-adds" -> {
                int at = question.indexOf(' ');
                String target = at < 0 ? question : question.substring(0, at), member = at < 0 ? null : question.substring(at + 1);
                for (FabricFacts f : set) {
                    for (String m : f.added.getOrDefault(target, new TreeSet<>())) {
                        int eq = m.indexOf('=');
                        if (member != null && !("," + m.substring(eq + 1) + ",").contains("," + member + ",")) continue;
                        String mixin = m.substring(0, eq);
                        out.add(mixin + org.kylebeep.legacyconnector.loader.SetAnswers1201.choice(answer(set, "peer", mixin)));
                    }
                }
            }
            default -> {
                return null;
            }
        }
        return out.isEmpty() ? "-" : kind.equals("peer") ? String.join(",", out) : TranslationDeps.digest(out.toString());
    }

    /** The classes of the other jars as one jar's translation sees them: every lookup is a recorded question when the translation records. */
    static final class Peers extends AbstractMap<String, ClassInfo> implements PeerMixins {
        private final Map<String, ClassInfo> all;
        private final TranslationDeps.Answers answers;

        Peers(Map<String, ClassInfo> all, TranslationDeps.Answers answers) {
            this.all = all;
            this.answers = answers;
        }

        private void asked(String kind, Object key) {
            if (answers != null && key instanceof String name) TranslationDeps.record(kind, name, () -> answers.answer(kind, name));
        }

        @Override
        public Set<String> adding(String target, String member) {
            asked("mixin-adds", PeerMixins.question(target, member));
            return PeerMixins.of(all).adding(target, member);
        }

        @Override
        public ClassInfo get(Object key) {
            asked("peer", key);
            ClassInfo c = all.get(key);
            if (answers != null) TranslationDeps.inherit(c);
            return c;
        }

        @Override
        public ClassInfo getOrDefault(Object key, ClassInfo fallback) {
            ClassInfo c = get(key);
            return c != null ? c : fallback;
        }

        @Override
        public boolean containsKey(Object key) {
            asked("peer", key);
            return all.containsKey(key);
        }

        /** Says nothing about the set: a caller only skips its lookups for an empty map. */
        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public Set<String> keySet() {
            return new AbstractSet<>() {
                @Override
                public boolean contains(Object o) {
                    return containsKey(o);
                }

                @Override
                public Iterator<String> iterator() {
                    return entrySet().stream().map(Entry::getKey).iterator();
                }

                @Override
                public int size() {
                    return entrySet().size();
                }
            };
        }

        @Override
        public Set<Entry<String, ClassInfo>> entrySet() {
            TranslationDeps.readWhole("the other mods' classes walked");
            return all.entrySet();
        }
    }
}
