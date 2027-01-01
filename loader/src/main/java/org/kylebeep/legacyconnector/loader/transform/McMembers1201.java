package org.kylebeep.legacyconnector.loader.transform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.ref.SoftReference;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * The declared members of every Minecraft 1.21.1 and NeoForge class ({@code mc-members.index.gz}, made by
 * {@code tools.McMembers1201Tool}): the knowledge {@link SoftLink1201} needs to tell which references of a Forge 1.20.1 mod cannot link.
 * Held softly: nothing reads it once the jars are translated.
 */
public final class McMembers1201 {
    /** Declared methods ({@code name+desc}) and fields ({@code name:desc}) of one class. */
    public record Members(Set<String> methods, Set<String> fields) {}

    private static SoftReference<Map<String, String>> lines = new SoftReference<>(null);
    private static final Map<String, Members> PARSED = new HashMap<>();
    private static Map<String, Members> testOverride;
    /** With {@link #testOverride}: the final methods ("owner.name+desc"), or null for unknown. */
    private static Set<String> testFinals;

    private McMembers1201() {}

    private static synchronized Map<String, String> lines() {
        Map<String, String> m = lines.get();
        if (m != null) return m;
        m = new HashMap<>(16384);
        try (InputStream raw = ForwardStage.D_1201.open("mc-members.index.gz")) {
            if (raw != null) {
                BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(raw), StandardCharsets.UTF_8));
                for (String l = r.readLine(); l != null; l = r.readLine()) {
                    int tab = l.indexOf('\t');
                    if (tab > 0) m.put(l.substring(0, tab), l);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Corrupt mc-members.index.gz", e);
        }
        lines = new SoftReference<>(m);
        PARSED.clear();
        return m;
    }

    /** Drops the loaded tables (perf.releaseLoaderData: after discovery; they are read again if needed). */
    public static synchronized void releaseCaches() {
        lines = new SoftReference<>(null);
        names = new SoftReference<>(null);
        statics = new SoftReference<>(null);
        finals = new SoftReference<>(null);
        PARSED.clear();
    }

    /** The members of a Minecraft or NeoForge class, or null when 1.21.1 has no such class. */
    public static synchronized Members get(String owner) {
        if (testOverride != null) return testOverride.get(owner);
        Map<String, String> all = lines();
        Members p = PARSED.get(owner);
        if (p != null) return p;
        String line = all.get(owner);
        if (line == null) return null;
        String[] f = line.split("\t", -1);
        Set<String> fields = new HashSet<>();
        // the index is of a developer's recompiled game; captured locals have the names of the game players run
        for (String field : split(f.length > 2 ? f[2] : "")) fields.add(CompilerNames1201.playersField(owner, field));
        p = new Members(split(f.length > 1 ? f[1] : ""), fields);
        PARSED.put(owner, p);
        return p;
    }

    private static SoftReference<Set<String>[]> names = new SoftReference<>(null);

    /** Every method name ([0]) and field name ([1]) any Minecraft or NeoForge 1.21.1 class declares (the offline audit asks whether a name exists anywhere). */
    @SuppressWarnings("unchecked")
    public static synchronized Set<String>[] allNames() {
        Set<String>[] n = names.get();
        if (n != null) return n;
        Set<String> methods = new HashSet<>(), fields = new HashSet<>();
        for (String line : lines().values()) {
            String[] f = line.split("\t", -1);
            if (f.length > 1) for (String m : f[1].split(" ")) if (!m.isEmpty()) methods.add(m.substring(0, m.indexOf('(') < 0 ? m.length() : m.indexOf('(')));
            if (f.length > 2) for (String m : f[2].split(" ")) if (!m.isEmpty()) fields.add(m.substring(0, m.indexOf(':') < 0 ? m.length() : m.indexOf(':')));
        }
        n = new Set[] {methods, fields};
        names = new SoftReference<>(n);
        return n;
    }

    public static boolean hasClass(String owner) {
        return get(owner) != null;
    }

    private static Set<String> split(String s) {
        Set<String> out = new HashSet<>();
        if (!s.isEmpty()) for (String x : s.split(" ")) out.add(x);
        return out;
    }

    private static SoftReference<Map<String, Set<String>>> statics = new SoftReference<>(null);

    /**
     * True/false when {@code owner} declares the method {@code name+desc} static / not static; null when the class or method is not in the index (or the
     * index is replaced for a test). The static methods come from {@code mc-static.index.gz}, made by the same tool.
     */
    public static synchronized Boolean isStatic(String owner, String nameAndDesc) {
        if (testOverride != null) return null;
        Members mm = get(owner);
        if (mm == null || !mm.methods().contains(nameAndDesc)) return null;
        Map<String, Set<String>> m = statics.get();
        if (m == null) {
            m = new HashMap<>();
            try (InputStream raw = ForwardStage.D_1201.open("mc-static.index.gz")) {
                if (raw == null) return null;
                BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(raw), StandardCharsets.UTF_8));
                for (String l = r.readLine(); l != null; l = r.readLine()) {
                    int tab = l.indexOf('\t');
                    if (tab > 0) m.put(l.substring(0, tab), split(l.substring(tab + 1)));
                }
            } catch (IOException e) {
                throw new IllegalStateException("Corrupt mc-static.index.gz", e);
            }
            statics = new SoftReference<>(m);
        }
        Set<String> s = m.get(owner);
        return s != null && s.contains(nameAndDesc);
    }

    private static SoftReference<Map<String, Set<String>>> finals = new SoftReference<>(null);

    /**
     * True/false when {@code owner} declares the method {@code name+desc} final / not final; null when the class or method is not in the index (or the
     * index is replaced for a test). The final methods come from {@code mc-final.index.gz}, made by the same tool.
     */
    public static synchronized Boolean isFinal(String owner, String nameAndDesc) {
        if (testOverride != null) return testFinals == null ? null : testFinals.contains(owner + "." + nameAndDesc);
        Members mm = get(owner);
        if (mm == null || !mm.methods().contains(nameAndDesc)) return null;
        Map<String, Set<String>> m = finals.get();
        if (m == null) {
            m = new HashMap<>();
            try (InputStream raw = ForwardStage.D_1201.open("mc-final.index.gz")) {
                if (raw == null) return null;
                BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(raw), StandardCharsets.UTF_8));
                for (String l = r.readLine(); l != null; l = r.readLine()) {
                    int tab = l.indexOf('\t');
                    if (tab > 0) m.put(l.substring(0, tab), split(l.substring(tab + 1)));
                }
            } catch (IOException e) {
                throw new IllegalStateException("Corrupt mc-final.index.gz", e);
            }
            finals = new SoftReference<>(m);
        }
        Set<String> s = m.get(owner);
        return s != null && s.contains(nameAndDesc);
    }

    private static SoftReference<Map<String, Members>> hiddenIndex = new SoftReference<>(null);

    /** The private and package-private members of a game class (methods {@code name+desc}; fields {@code name:desc}, {@code #f} suffix when final); null when it has none. */
    public static synchronized Members hidden(String owner) {
        if (testOverride != null) return null;
        Map<String, Members> m = hiddenIndex.get();
        if (m == null) {
            m = new HashMap<>();
            try (InputStream raw = ForwardStage.D_1201.open("mc-private.index.gz")) {
                if (raw != null) {
                    BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(raw), StandardCharsets.UTF_8));
                    for (String l = r.readLine(); l != null; l = r.readLine()) {
                        String[] f = l.split("\t", -1);
                        m.put(f[0], new Members(split(f.length > 1 ? f[1] : ""), split(f.length > 2 ? f[2] : "")));
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("Corrupt mc-private.index.gz", e);
            }
            hiddenIndex = new SoftReference<>(m);
        }
        return m.get(owner);
    }

    private static SoftReference<Map<String, Set<String>>> publicFinalIndex = new SoftReference<>(null);

    /**
     * The public final fields ({@code name:desc}) a game class declares ({@code mc-public-final-fields.txt.gz}, {@code tools/dev/gen_mc_final_fields.py}; the
     * other finals are in {@link #hidden}, marked {@code #f}); empty when it has none.
     */
    public static synchronized Set<String> publicFinalFields(String owner) {
        if (testOverride != null) return Set.of();
        Map<String, Set<String>> m = publicFinalIndex.get();
        if (m == null) {
            m = new HashMap<>();
            try (InputStream raw = ForwardStage.D_1201.open("mc-public-final-fields.txt.gz")) {
                if (raw != null) {
                    BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(raw), StandardCharsets.UTF_8));
                    for (String l = r.readLine(); l != null; l = r.readLine()) {
                        int tab = l.indexOf('\t');
                        if (tab > 0) m.put(l.substring(0, tab), split(l.substring(tab + 1)));
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("Corrupt mc-public-final-fields.txt.gz", e);
            }
            publicFinalIndex = new SoftReference<>(m);
        }
        return m.getOrDefault(owner, Set.of());
    }

    /** Test hook: replaces the index (class to members); null restores the real one. */
    static synchronized void setForTests(Map<String, Members> classes) {
        testOverride = classes;
        if (classes == null) testFinals = null;
    }

    /** Test hook beside {@link #setForTests}: the final methods ("owner.name+desc"). */
    static synchronized void setFinalsForTests(Set<String> finalMethods) {
        testFinals = finalMethods;
    }
}
