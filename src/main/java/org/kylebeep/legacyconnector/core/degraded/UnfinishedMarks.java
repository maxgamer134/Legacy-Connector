package org.kylebeep.legacyconnector.core.degraded;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.kylebeep.legacyconnector.core.degraded.Degraded.Called;

/**
 * Puts together what a jar refers to and what was called. The loader lists the members of unfinished API of every jar in
 * {@code logs/legacyconnector-audit.json} ({@code unfinished}, by the keys the calls are counted under); this says of each whether it was called
 * while playing, only at other times, or not at all.
 *
 * <p>"No call seen" is not "never needed": where the layer has an answer of its own for a member, the call does not reach the stub.
 */
public final class UnfinishedMarks {
    /** No list to go by: no marks. */
    public static final UnfinishedMarks NONE = new UnfinishedMarks(List.of());

    /** The heading the loader gives those members in a jar's part of the report ({@code LinkReport.SYNTHESIZED}). */
    static final String HEADING = "  Synthesized legacy APIs (link, but have no behaviour yet)";
    private static final String ITEM = "    - ";
    private static final String FROM = "   <- ";
    private static final Pattern MARK = Pattern.compile("   \\[(?:called|no call)[^\\]]*\\]$");
    /** Where the loader puts the old game's classes. */
    private static final Pattern RELOCATED = Pattern.compile("^legacyconnector(?:_synth)?\\.v[0-9a-z_]+\\.");

    private record Jar(String file, String mc, List<String> mods, Set<String> counted, int notCounted) {}

    private final List<Jar> jars;

    private UnfinishedMarks(List<Jar> jars) {
        this.jars = jars;
    }

    private static Path readFrom;
    private static UnfinishedMarks read = NONE;

    /** The lists of the running game; the loader writes the file once, before any mod is made. {@link #NONE} when there is none. */
    public static synchronized UnfinishedMarks of(Path auditJson) {
        if (!auditJson.equals(readFrom)) {
            read = read(auditJson);
            readFrom = auditJson;
        }
        return read;
    }

    /** Reads the file, leaving out the audits, which are most of it. An older file has no {@code unfinished}: its jars get no marks. */
    static UnfinishedMarks read(Path auditJson) {
        if (!Files.isRegularFile(auditJson)) return NONE;
        List<Jar> jars = new ArrayList<>();
        try (Reader text = Files.newBufferedReader(auditJson, StandardCharsets.UTF_8); JsonReader in = new JsonReader(text)) {
            in.beginArray();
            while (in.hasNext()) {
                Jar jar = jar(in);
                if (jar != null) jars.add(jar);
            }
        } catch (IOException | RuntimeException e) {
            return NONE;
        }
        return new UnfinishedMarks(jars);
    }

    private static Jar jar(JsonReader in) throws IOException {
        String file = null, mc = null;
        List<String> mods = new ArrayList<>();
        Set<String> counted = null;
        int notCounted = 0;
        in.beginObject();
        while (in.hasNext()) {
            switch (in.nextName()) {
                case "jar" -> file = in.nextString();
                case "mc" -> mc = in.nextString();
                case "mods" -> {
                    in.beginArray();
                    while (in.hasNext()) {
                        in.beginObject();
                        while (in.hasNext()) {
                            if (in.nextName().equals("id") && in.peek() == JsonToken.STRING) mods.add(in.nextString());
                            else in.skipValue();
                        }
                        in.endObject();
                    }
                    in.endArray();
                }
                case "unfinished" -> {
                    in.beginObject();
                    while (in.hasNext()) {
                        String name = in.nextName();
                        if (name.equals("counted")) counted = strings(in);
                        else if (name.equals("notCounted")) notCounted = strings(in).size();
                        else in.skipValue();
                    }
                    in.endObject();
                }
                default -> in.skipValue();
            }
        }
        in.endObject();
        return file == null || mc == null || counted == null ? null : new Jar(file, mc, mods, counted, notCounted);
    }

    private static Set<String> strings(JsonReader in) throws IOException {
        Set<String> out = new HashSet<>();
        in.beginArray();
        while (in.hasNext()) out.add(dotted(in.nextString()));
        in.endArray();
        return out;
    }

    /** The report writes every member with dots only. */
    private static String dotted(String key) {
        return key.replace('/', '.');
    }

    // ------------------------------------------------------------------ what was called

    private enum Seen { PLAYING, OTHER, NONE }

    /** dotted key -> mod -> {calls while playing, calls at other times}. The ledgers are flushed by the caller. */
    private static Map<String, Map<String, long[]>> called() {
        Map<String, Map<String, long[]>> out = new HashMap<>();
        for (Called c : Degraded.unfinished()) {
            add(out, dotted(c.key()), c);
            String plain = withoutReceiver(c.key());
            if (plain != null) add(out, dotted(plain), c);
        }
        return out;
    }

    private static void add(Map<String, Map<String, long[]>> out, String key, Called c) {
        long[] n = out.computeIfAbsent(key, k -> new HashMap<>()).computeIfAbsent(c.owner(), k -> new long[2]);
        n[0] += c.playing();
        n[1] += c.other();
    }

    /** A {@code super} call of a missing method is counted with its object as the first argument, the loader lists the method without it. Null: no such key. */
    static String withoutReceiver(String key) {
        int paren = key.indexOf('('), dot = paren < 0 ? -1 : key.lastIndexOf('.', paren), end = key.indexOf(';');
        if (dot <= 0 || end < 0 || !key.startsWith("(L", paren)) return null;
        String owner = key.substring(0, dot).replace('.', '/'), first = key.substring(paren + 2, end);
        return first.equals(owner) || first.endsWith("/" + owner) ? key.substring(0, paren + 1) + key.substring(end + 1) : null;
    }

    private static Seen seen(Map<String, long[]> byMod) {
        if (byMod == null) return Seen.NONE;
        boolean other = false;
        for (long[] n : byMod.values()) {
            if (n[0] > 0) return Seen.PLAYING;
            other |= n[1] > 0;
        }
        return other ? Seen.OTHER : Seen.NONE;
    }

    private static boolean counts(Jar jar) {
        return jar.mc.equals("1.20.1") || LedgerSwitches.enabled(Degraded.Ledger.CENSUS); // soft links are always counted
    }

    private static boolean cut(Jar jar, Map<String, Map<String, long[]>> called) {
        return called.containsKey(dotted(Ledgers.OVERFLOW_KEY)) || jar.mods.stream().anyMatch(Degraded::unfinishedCut);
    }

    private static String mark(Jar jar, Map<String, long[]> byMod, boolean cut) {
        Map<String, long[]> own = new HashMap<>();
        if (byMod != null) byMod.forEach((mod, n) -> {
            if (jar.mods.contains(mod)) own.put(mod, n);
        });
        Seen all = seen(byMod), its = seen(own);
        // the mod of a call is only looked at now and then, so the calls of another mod may hide those of this one
        String who = its == all ? "" : ", by another mod";
        return switch (all) {
            case PLAYING -> "[called while playing" + who + "]";
            case OTHER -> "[called, not while playing" + who + "]";
            case NONE -> cut ? "[no call seen, but not every call was kept]" : "[no call seen]";
        };
    }

    // ------------------------------------------------------------------ output

    /** The loader's report with a mark behind each member of the jars' lists; marks of an earlier writing are replaced. */
    public String mark(String report) {
        if (jars.isEmpty()) return report;
        Map<String, Map<String, long[]>> called = called();
        StringBuilder out = new StringBuilder(report.length() + 1024);
        Jar jar = null;
        boolean inside = false, cut = false;
        int from = 0;
        while (from < report.length()) {
            int nl = report.indexOf('\n', from);
            int end = nl < 0 ? report.length() : nl;
            String line = report.substring(from, end);
            if (!line.isEmpty() && line.charAt(0) != ' ') {
                jar = jarOf(line);
                cut = jar != null && cut(jar, called);
                inside = false;
            } else if (!line.startsWith(ITEM)) {
                inside = line.startsWith(HEADING);
            } else if (inside && jar != null && counts(jar) && line.contains(FROM)) {
                line = MARK.matcher(line).replaceFirst("");
                String member = RELOCATED.matcher(line.substring(ITEM.length(), line.indexOf(FROM))).replaceFirst("");
                if (jar.counted.contains(member)) line += "   " + mark(jar, called.get(member), cut);
            }
            out.append(line);
            if (nl >= 0) out.append('\n');
            from = end + 1;
        }
        return out.toString();
    }

    private Jar jarOf(String header) {
        for (Jar j : jars) if (header.startsWith(j.file + "  [" + j.mc)) return j;
        return null;
    }

    /** One line about the jar of a mod, or null: how many of the members it refers to were called. */
    String summary(String mod) {
        for (Jar j : jars) {
            if (!j.mods.contains(mod) || !counts(j) || j.counted.isEmpty()) continue;
            Map<String, Map<String, long[]>> called = called();
            int[] n = new int[Seen.values().length];
            for (String member : j.counted) n[seen(called.get(member)).ordinal()]++;
            return "of the " + j.counted.size() + " unfinished members its jar refers to: " + n[Seen.PLAYING.ordinal()] + " called while playing, " + n[Seen.OTHER.ordinal()]
                    + " only at other times, " + n[Seen.NONE.ordinal()] + " with no call seen" + (cut(j, called) ? " (not every call was kept)" : "")
                    + (j.notCounted > 0 ? "; " + j.notCounted + " more (fields, constructors) are not counted" : "");
        }
        return null;
    }
}
