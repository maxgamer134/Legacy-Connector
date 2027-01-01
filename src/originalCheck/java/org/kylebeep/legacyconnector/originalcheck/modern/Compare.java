package org.kylebeep.legacyconnector.originalcheck.modern;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Holds our answers against the original's and gives every member of the list one status. A member is the same only when every call on it answered the same;
 * what answers another thing in each run of the original, or too little to tell, is said so and not counted as checked.
 *
 * <p>{@code Compare <version> <index.tsv> <members.tsv> <original> <original backwards> <ours> <known.tsv> <status.tsv out> [part]}: exit 0 as the original,
 * 1 differences, 3 not run. With {@code part} only some classes were asked, so a line of known.tsv without its difference is no fault.</p>
 */
public final class Compare {
    private record Known(Pattern member, Pattern difference, String reason, int most, int[] seen) {}

    /** Two ways to write the same thing: what it matches on its side is replaced before the answers are compared. */
    private record Same(String side, Pattern text, String by, String reason, int[] seen) {}

    private record Case(String member, String call) {}

    private final Map<String, Case> cases = new LinkedHashMap<>();
    private final List<Known> known = new ArrayList<>();
    private final List<Same> same = new ArrayList<>();
    private final Map<String, String> tags = new HashMap<>();
    private final Map<String, String> status = new TreeMap<>(), detail = new HashMap<>();
    private final List<String> differences = new ArrayList<>();
    private int calls;

    public static void main(String[] args) throws IOException {
        int code;
        try {
            code = new Compare().run(args);
        } catch (IOException | RuntimeException e) {
            System.out.println("original check " + args[0] + ": NOT RUN (" + e + ")");
            code = 3;
        }
        System.exit(code);
    }

    private int run(String[] args) throws IOException {
        for (String line : Files.readAllLines(Path.of(args[1]))) {
            String[] p = line.split("\t", -1);
            if (p[0].equals("case")) cases.put(p[1] + "\t" + p[2], new Case(p[4] + "\t" + p[5] + "\t" + p[6], p[7]));
        }
        for (String line : Files.readAllLines(Path.of(args[6]))) {
            String[] p = line.split("\t", -1);
            if (line.startsWith("#") || line.isBlank() || !p[0].equals("*") && !p[0].equals(args[0])) continue;
            if (p.length < 5) throw new IOException("a line of known.tsv without its five columns: " + line);
            if (p[1].startsWith("=")) {
                if (!p[1].matches("=(original|ours|both)")) throw new IOException("neither side: " + line);
                same.add(new Same(p[1].substring(1), Pattern.compile(p[2]), p[3], p[4], new int[1]));
                continue;
            }
            known.add(new Known(Pattern.compile(p[1]), Pattern.compile(p[2]), p[3], Integer.parseInt(p[4]), new int[1]));
        }
        Map<String, String> original = answers(args[3]), again = answers(args[4]), ours = answers(args[5]);
        tags(Path.of(args[6]).resolveSibling("../../../loader/src/main/resources/legacyconnector/forward/1.20.1").normalize());
        original.replaceAll((k, v) -> plainly("original", v));
        again.replaceAll((k, v) -> plainly("original", v));
        ours.replaceAll((k, v) -> plainly("ours", v));
        if (cases.isEmpty() || !original.keySet().equals(cases.keySet()) || !again.keySet().equals(cases.keySet()) || !ours.keySet().equals(cases.keySet())) {
            throw new IOException("the sides did not answer the same calls: " + cases.size() + " asked, " + original.size() + ", " + again.size() + ", " + ours.size() + " answers");
        }
        // the comparison itself first: answers changed on purpose have to be found, each of them
        Map<String, String> spoiled = new HashMap<>(ours);
        int changed = 0, step = Math.max(1, cases.size() / 50);
        List<String> keys = new ArrayList<>(cases.keySet());
        for (int i = 0; i < keys.size(); i += step) {
            String k = keys.get(i);
            if (!plain(original.get(k), again.get(k)) || !original.get(k).equals(ours.get(k))) continue;
            spoiled.put(k, original.get(k) + "!");
            changed++;
        }
        int before = count(original, again, ours), after = count(original, again, spoiled);
        if (changed == 0 || after - before != changed) throw new IOException("the comparison missed changed answers: " + changed + " changed, " + (after - before) + " found");
        judge(original, again, ours);

        List<String> out = new ArrayList<>();
        Map<String, Integer> sums = new TreeMap<>();
        for (String line : Files.readAllLines(Path.of(args[2]))) {
            String[] p = line.split("\t", -1);
            String key = p[0] + "\t" + p[1] + "\t" + p[2], s = p[3], d = p[4];
            if (s.equals("called")) {
                s = status.getOrDefault(key, "not checked");
                d = detail.getOrDefault(key, "");
            } else {
                d = s + ": " + d;
                s = s.equals("needs a world") ? "needs a world" : "not checked";
            }
            sums.merge(s, 1, Integer::sum);
            out.add(key + "\t" + s + "\t" + d);
        }
        if (out.isEmpty()) throw new IOException("no members");
        Files.write(Path.of(args[7]), out);
        boolean part = args.length > 8 && args[8].equals("part");
        List<String> stale = new ArrayList<>();
        for (Same s : same) if (s.seen[0] == 0 && !part) stale.add("known.tsv: nowhere written like that any more: " + s.text);
        for (Known k : known) {
            if (k.seen[0] == 0 && !part) stale.add("known.tsv: no such difference any more: " + k.member);
            if (k.seen[0] > k.most) stale.add("known.tsv: " + k.seen[0] + " calls differ where " + k.most + " did: " + k.member);
        }
        differences.stream().limit(400).forEach(System.out::println);
        stale.forEach(System.out::println);
        boolean ok = differences.isEmpty() && stale.isEmpty();
        System.out.println("original check " + args[0] + ": " + (ok ? "ok" : "FAILED") + ", " + calls + " answers compared, " + changed + " changed on purpose and found, " + differences.size()
                + " differ; members " + sums);
        return ok ? 0 : 1;
    }

    private static final Pattern TAG = Pattern.compile("(TagKey\\[minecraft:\\w+ / )forge:([\\w/]+)\\]");

    /** Forge's tags under the names the layer gives them, from the layer's own two lists. */
    private void tags(Path tables) throws IOException {
        List<String> now = new ArrayList<>();
        for (String line : Files.readAllLines(tables.resolve("c-tags.txt"))) if (!line.startsWith("#") && line.contains("/")) now.add(line.trim().replaceFirst("^\\w+/", ""));
        for (String t : now) tags.put(t, "c:" + t);
        for (String line : Files.readAllLines(tables.resolve("forge-c-tag-pairs.tsv"))) {
            String[] p = line.split("\t");
            if (!line.startsWith("#") && p.length > 1) tags.put(p[0], "c:" + p[1]);
        }
        if (now.isEmpty()) throw new IOException("no tags in " + tables);
    }

    private String plainly(String side, String answer) {
        if (side.equals("original") && answer.contains("TagKey[")) answer = TAG.matcher(answer).replaceAll(m -> java.util.regex.Matcher.quoteReplacement(m.group(1) + tags.getOrDefault(m.group(2), "forge:" + m.group(2)) + "]"));
        for (Same s : same) {
            if (!s.side.equals("both") && !s.side.equals(side)) continue;
            var m = s.text.matcher(answer);
            if (!m.find()) continue;
            s.seen[0]++;
            answer = m.replaceAll(s.by);
        }
        return answer;
    }

    private static Map<String, String> answers(String file) throws IOException {
        Map<String, String> out = new HashMap<>();
        for (String line : Files.readAllLines(Path.of(file))) {
            String[] p = line.split("\t", 3);
            out.put(p[0] + "\t" + p[1], p[2]);
        }
        return out;
    }

    /** The original says the same each time, and says something. */
    private static boolean plain(String one, String two) {
        return one.equals(two) && little(one) == null;
    }

    private static String little(String answer) {
        if (answer.startsWith("throws ") || answer.startsWith("failed: ") || answer.equals("no answer in time")) return "the original gives no answer here";
        if (answer.equals("done")) return "gives nothing back";
        String rest = answer.replaceAll(Show.OPAQUE + "\\w+", "").replaceAll("\\w+=|\\w+\\{|[\\[\\]{}#, ]|\\bon\\b|\\bno value\\b", "");
        return rest.isEmpty() ? "the answer says only its kind" : null;
    }

    private static int count(Map<String, String> original, Map<String, String> again, Map<String, String> ours) {
        int n = 0;
        for (var e : original.entrySet()) if (plain(e.getValue(), again.get(e.getKey())) && !e.getValue().equals(ours.get(e.getKey()))) n++;
        return n;
    }

    private static final List<String> WORST = List.of("only linked", "not comparable", "same", "by design", "differs", "lacking");

    private void judge(Map<String, String> original, Map<String, String> again, Map<String, String> ours) {
        for (var e : cases.entrySet()) {
            String o = original.get(e.getKey()), u = ours.get(e.getKey()), member = e.getValue().member, s, d = "";
            String short_ = little(o);
            if (u.matches("throws java\\.lang\\.(NoSuch(Method|Field)|NoClassDefFound|AbstractMethod|IncompatibleClassChange|Verify|UnsatisfiedLink|IllegalAccess)Error.*")
                    || u.startsWith("throws java.lang.UnsupportedOperationException") || u.startsWith("throws a SoftLinkException")) {
                s = "lacking";
                d = u + " | in " + e.getValue().call;
            } else if (!o.equals(again.get(e.getKey()))) {
                s = "not comparable";
                d = "the original answers another thing each time";
            } else if (short_ != null) {
                s = o.equals(u) ? "only linked" : "not comparable";
                d = short_;
            } else if (o.equals(u)) {
                s = "same";
                calls++;
            } else {
                calls++;
                s = "differs";
                d = e.getValue().call + ": original " + cut(o, u) + " | ours " + cut(u, o);
            }
            if (s.equals("differs") || s.equals("lacking")) {
                String[] m = member.split("\t");
                for (Known k : known) {
                    if (!k.member.matcher(m[0] + "." + m[1]).matches() && !k.member.matcher(m[0] + "." + e.getValue().call.replaceFirst("\\(.*", "").replaceFirst(".*\\.", "")).matches()
                            || !k.difference.matcher(d).find()) continue;
                    k.seen[0]++;
                    s = "by design";
                    d = k.reason;
                    break;
                }
            }
            if (s.equals("differs") || s.equals("lacking")) differences.add(s + "\t" + member + "\t" + d);
            String was = status.get(member);
            if (was == null || WORST.indexOf(s) > WORST.indexOf(was)) {
                status.put(member, s);
                detail.put(member, d);
            }
        }
    }

    /** The part of the answer around the first difference. */
    private static String cut(String a, String b) {
        int i = 0;
        while (i < a.length() && i < b.length() && a.charAt(i) == b.charAt(i)) i++;
        int from = Math.max(0, i - 60);
        return (from > 0 ? "..." : "") + a.substring(from, Math.min(a.length(), i + 120)) + (i + 120 < a.length() ? "..." : "");
    }
}
