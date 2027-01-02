package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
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
import org.junit.jupiter.api.Test;

/**
 * A wrong row of the 1.20.1 migration tables links and then misbehaves: {@code IronGolem.Crackiness} was mapped to a 1.21.1 class that exists but has none
 * of the enum's constants. This test checks every hand row against the committed 1.21.1 index ({@code mc-members.index.gz}, {@link McMembers1201}):
 * <ul>
 *   <li>a class row's target is a Minecraft/NeoForge class of 1.21.1 or a helper/shim class of this repository;</li>
 *   <li>the target of a class row has the kind of the old class (an enum stays an enum) and keeps most of its members, unless the row is listed with a
 *       reason in {@code legacyconnector/audit/mc-classes-shape-waivers.txt} (shapes of the old classes: {@code mc-classes-shapes.tsv}, written by
 *       {@code tools/dev/audit_1201_tables.py shapes} from Mojang's 1.20.1 mappings);</li>
 *   <li>a member row renames to a member that exists (on the target class or above it); a bridge row's new method exists with its descriptor;</li>
 *   <li>a call row that renames in place ({@code =}) names a method that exists, one that goes to a helper names a helper method that exists.</li>
 * </ul>
 */
class Mc1201TablesAuditTest {
    private static final Path SRC = Path.of("..", "src", "main", "java");
    private static final Set<String> IGNORED = Set.of("<init>", "<clinit>", "values", "valueOf", "$VALUES", "$values", "toString", "hashCode", "equals", "getClass",
            "name", "ordinal", "compareTo", "getMessage", "getDeclaringClass", "describeConstable", "wait", "notify", "notifyAll", "clone", "finalize");

    private final Mc1201Hierarchy hierarchy = new Mc1201Hierarchy();
    private final McHostIndex1201 index = new McHostIndex1201(hierarchy);

    private static List<String> lines(InputStream in) throws IOException {
        List<String> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String l = r.readLine(); l != null; l = r.readLine()) if (!l.isEmpty() && l.charAt(0) != '#') out.add(l);
        }
        return out;
    }

    private static List<String[]> rows(String file) throws IOException {
        List<String[]> out = new ArrayList<>();
        try (InputStream in = ForwardStage.D_1201.open(file)) {
            for (String l : lines(in)) out.add(l.split("\t", -1));
        }
        return out;
    }

    private static boolean repoHas(String internalName) {
        Path java = SRC.resolve(internalName.split("\\$")[0] + ".java");
        return Files.exists(java);
    }

    private Map<String, String> classMap() throws IOException {
        Map<String, String> m = new HashMap<>();
        for (String[] r : rows("mc-classes.tsv")) m.put(r[0], r[1]);
        return m;
    }

    private static String mapDesc(String desc, Map<String, String> cm) {
        StringBuilder sb = new StringBuilder();
        java.util.regex.Matcher m = Pattern.compile("L([^;]+);").matcher(desc);
        while (m.find()) m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement("L" + cm.getOrDefault(m.group(1), m.group(1)) + ";"));
        m.appendTail(sb);
        return sb.toString();
    }

    private boolean hasMethod(String owner, String name, String desc, Map<String, String> cm) {
        HostIndexLookup l = lookup(owner, name);
        if (l == null) return true; // not an indexed class (helper): nothing to compare with
        if (desc == null) return !l.chain.isEmpty() || !l.complete;
        return l.chain.contains(desc) || l.chain.contains(mapDesc(desc, cm)) || !l.complete;
    }

    private record HostIndexLookup(List<String> chain, boolean complete) {}

    private HostIndexLookup lookup(String owner, String name) {
        var l = index.methods(owner, name);
        return l == null ? null : new HostIndexLookup(l.chain(), l.chainComplete());
    }

    private boolean hasMember(String owner, String name, boolean field, Map<String, String> cm) {
        if (field) {
            Boolean b = index.hasField(owner, name);
            return b == null || b;
        }
        return hasMethod(owner, name, null, cm);
    }

    /**
     * A call row that moves an instance call of a client class to a static helper types the helper's receiver as the call's owner (or Object): with another
     * client class there, verifying the caller has to load both to check the assignment, and a common class holding the call fails to link on a dedicated
     * server (a Quark module with {@code EditBox.setFocus} as {@code Gui1192.setFocus(AbstractWidget, boolean)}).
     */
    @Test
    void clientReceiverHelpersTakeTheCallOwner() throws IOException {
        List<String> bad = new ArrayList<>();
        for (ForwardStage stage : ForwardStage.ALL) {
            try (InputStream in = stage.open("mc-calls.tsv")) {
                if (in == null) continue;
                for (String l : lines(in)) {
                    String[] c = l.split("\t", -1);
                    if (c.length < 6 || c[1].equals("<init>") || c[3].startsWith("=") || !c[5].startsWith("(")) continue;
                    org.objectweb.asm.Type[] hp = org.objectweb.asm.Type.getArgumentTypes(c[5]);
                    org.objectweb.asm.Type[] op = org.objectweb.asm.Type.getArgumentTypes(c[2]);
                    if (hp.length != op.length + 1 || hp[0].getSort() != org.objectweb.asm.Type.OBJECT) continue;
                    String receiver = hp[0].getInternalName();
                    if (!receiver.equals(c[0]) && receiver.startsWith("net/minecraft/client/")) bad.add(stage + ": " + c[0] + "." + c[1] + c[2] + " -> " + receiver);
                }
            }
        }
        assertTrue(bad.isEmpty(), "helpers whose receiver is another client class: " + bad);
    }

    @Test
    void classRowsPointAtClassesThatExist() throws IOException {
        List<String> bad = new ArrayList<>();
        for (String[] r : rows("mc-classes.tsv")) {
            String n = r[1];
            if (McMembers1201.hasClass(n)) continue;
            // an inner class without a name whose number belongs to another one now: nothing there takes a mod's change
            if (n.equals(r[0] + "$gone") && r[0].matches(".*\\$\\d+") && McMembers1201.hasClass(r[0].substring(0, r[0].lastIndexOf('$')))) continue;
            if (n.startsWith("com/mojang/serialization/")) continue; // DataFixerUpper: a library, not in the Minecraft index
            if (n.startsWith("com/mojang/realmsclient/")) continue; // not in the index either
            if (Files.isDirectory(SRC) && (n.startsWith("org/kylebeep/") || n.startsWith("legacyconnector/")) && repoHas(n)) continue;
            if (!Files.isDirectory(SRC) && (n.startsWith("org/kylebeep/") || n.startsWith("legacyconnector/"))) continue; // repository sources not visible
            bad.add(r[0] + " -> " + n);
        }
        assertTrue(bad.isEmpty(), "mc-classes.tsv rows whose target is neither a 1.21.1 class nor a class of this repository:\n" + String.join("\n", bad));
    }

    @Test
    void classRowsKeepTheKindAndMostMembersOfTheOldClass() throws IOException {
        Set<String> waived = new HashSet<>();
        try (InputStream in = Mc1201TablesAuditTest.class.getResourceAsStream("/legacyconnector/audit/mc-classes-shape-waivers.txt")) {
            for (String l : lines(in)) waived.add(l.split("\t")[0].trim());
        }
        Map<String, String> cm = classMap();
        List<String> bad = new ArrayList<>();
        try (InputStream in = Mc1201TablesAuditTest.class.getResourceAsStream("/legacyconnector/audit/mc-classes-shapes.tsv")) {
            for (String l : lines(in)) {
                String[] p = l.split("\t", -1);
                String old = p[0];
                String neu = cm.get(old);
                if (neu == null || !McMembers1201.hasClass(neu) || waived.contains(old)) continue;
                boolean oldEnum = p[1].equals("enum");
                boolean newEnum = isEnum(neu);
                if (oldEnum != newEnum) {
                    bad.add(old + " -> " + neu + ": was " + p[1] + ", the target " + (newEnum ? "is an enum" : "is not an enum"));
                    continue;
                }
                Set<String> have = memberNames(neu);
                List<String> old1 = new ArrayList<>();
                for (String n : p.length > 2 ? p[2].split(",") : new String[0]) if (!n.isEmpty() && !IGNORED.contains(n)) old1.add(n);
                List<String> missing = new ArrayList<>();
                for (String n : old1) if (!have.contains(n)) missing.add(n);
                if (!old1.isEmpty() && missing.size() * 10 > old1.size() * 3) {
                    bad.add(old + " -> " + neu + ": " + missing.size() + " of " + old1.size() + " members of the old class are not on the target, e.g. "
                            + missing.subList(0, Math.min(6, missing.size())));
                }
            }
        }
        assertTrue(bad.isEmpty(), "mc-classes.tsv rows whose target has another shape than the old class (fix the row, or list the old class in "
                + "mc-classes-shape-waivers.txt with the reason it is fine):\n" + String.join("\n", bad));
    }

    private boolean isEnum(String c) {
        return hierarchy.supers(c).contains("java/lang/Enum");
    }

    private Set<String> memberNames(String c) {
        Set<String> out = new HashSet<>();
        collect(c, out, new HashSet<>());
        return out;
    }

    private void collect(String c, Set<String> out, Set<String> seen) {
        if (!seen.add(c)) return;
        McMembers1201.Members m = McMembers1201.get(c);
        if (m != null) {
            for (String x : m.methods()) out.add(x.substring(0, x.indexOf('(')));
            for (String x : m.fields()) out.add(x.substring(0, x.indexOf(':')));
        }
        for (String s : hierarchy.supers(c)) collect(s, out, seen);
    }

    @Test
    void memberRowsRenameToMembersThatExist() throws IOException {
        Map<String, String> cm = classMap();
        List<String> bad = new ArrayList<>();
        for (String[] r : rows("mc-members.tsv")) {
            String owner = cm.getOrDefault(r[0], r[0]);
            if (!McMembers1201.hasClass(owner)) continue;
            boolean field = r[2].startsWith(":");
            if (!hasMember(owner, r[3], field, cm)) bad.add(owner + " " + r[1] + " -> " + r[3]);
        }
        assertTrue(bad.isEmpty(), "mc-members.tsv rows whose new name does not exist on the target:\n" + String.join("\n", bad));
    }

    @Test
    void bridgeRowsDeclareMethodsThatExist() throws IOException {
        Map<String, String> cm = classMap();
        List<String> bad = new ArrayList<>();
        for (String[] r : rows("mc-bridges.tsv")) {
            String owner = cm.getOrDefault(r[0], r[0]);
            if (!McMembers1201.hasClass(owner)) continue;
            if (r[6].startsWith("mark:")) continue;   // no 1.21.1 method: the layer calls the old one through an interface
            if (!hasMethod(owner, r[3], r[4], cm)) bad.add(owner + " " + r[3] + r[4]);
        }
        assertTrue(bad.isEmpty(), "mc-bridges.tsv rows whose 1.21.1 method does not exist:\n" + String.join("\n", bad));
    }

    @Test
    void inPlaceCallRowsAndHelperRowsPointAtMethodsThatExist() throws IOException {
        Map<String, String> cm = classMap();
        List<String> bad = new ArrayList<>();
        for (String[] r : rows("mc-calls.tsv")) {
            String owner = cm.getOrDefault(r[0], r[0]);
            String helper = r[3];
            if (helper.startsWith("=")) {
                String newName = helper.startsWith("=args:") ? helper.substring("=args:".length()) : helper.equals("=args") || r[4].equals("-") ? r[1] : r[4];
                String newDesc = r.length > 5 && r[5].startsWith("(") ? r[5] : null;
                if (McMembers1201.hasClass(owner) && !hasMethod(owner, newName, newDesc, cm)) {
                    bad.add("in place: " + owner + " " + r[1] + r[2] + " -> " + newName + (newDesc == null ? "" : newDesc));
                }
            } else if (McMembers1201.hasClass(helper)) {
                if (!hasMethod(helper, r[4], null, cm)) bad.add("helper method missing: " + helper + "." + r[4]);   // a factory of the game itself
            } else if (!helper.equals("-") && Files.isDirectory(SRC)) {
                String method = r[4].equals("-") ? r[1] : r[4];
                String file = (helper.contains("/") ? helper : "org/kylebeep/legacyconnector/v1_20_1/migrate/" + helper).replaceFirst("\\$.*", "");
                Path java = SRC.resolve(file + ".java");
                if (!Files.exists(java)) {
                    bad.add("helper class missing: " + helper);
                    continue;
                }
                String text = Files.readString(java);
                if (!method.equals("<init>") && !Pattern.compile("\\b" + Pattern.quote(method) + "\\s*\\(").matcher(text).find()) {
                    bad.add("helper method missing: " + helper + "." + method);
                }
            }
        }
        assertTrue(bad.isEmpty(), "mc-calls.tsv rows whose target does not exist:\n" + String.join("\n", bad));
    }

    /**
     * stand-in-supers.tsv names every top-level stand-in class mc-classes.tsv renames a 1.20.1 class to, with the super class its source declares
     * (frame merges of two mod classes extending different stand-ins need the stand-ins' own chain).
     */
    /**
     * A class is renamed by one row per stage table. The loader keeps the last row it reads, whatever its provenance, so a hand row followed by a
     * generated row of the same class lost to it (version_index.py emit drops such generated rows; a hand edit must too).
     */
    @Test
    void noClassIsRenamedTwiceInOneTable() throws java.io.IOException {
        List<String> bad = new ArrayList<>();
        Path forward = Path.of("src", "main", "resources", "legacyconnector", "forward");
        try (var stages = Files.list(forward)) {
            for (Path stage : stages.filter(Files::isDirectory).sorted().toList()) {
                try (var tables = Files.list(stage)) {
                    for (Path table : tables.filter(t -> t.getFileName().toString().endsWith("-classes.tsv")).sorted().toList()) {
                        Set<String> seen = new java.util.HashSet<>();
                        for (String line : Files.readAllLines(table)) {
                            if (line.isBlank() || line.startsWith("#")) continue;
                            String old = line.split("\t", 2)[0];
                            if (!seen.add(old)) bad.add(forward.relativize(table) + ": " + old);
                        }
                    }
                }
            }
        }
        assertTrue(bad.isEmpty(), "classes renamed by two rows of one table (the later row wins in the loader):\n" + String.join("\n", bad));
    }

    private static final Path FORWARD = Path.of("src", "main", "resources", "legacyconnector", "forward");

    /** The non-comment rows of one stage table, split on tabs and stripped; empty when the stage has no such table. */
    private static List<String[]> stageRows(Path stage, String table) throws IOException {
        Path file = stage.resolve(table);
        List<String[]> out = new ArrayList<>();
        if (!Files.isRegularFile(file)) return out;
        for (String line : Files.readAllLines(file)) {
            if (line.isBlank() || line.startsWith("#")) continue;
            out.add(line.strip().split("\t", -1));
        }
        return out;
    }

    /** The target columns of a call row with trailing "-" placeholders dropped ("Helper name -" and "Helper name" are the same row). */
    private static String callTarget(String[] row, int from) {
        int end = row.length;
        while (end > from && (row[end - 1].isEmpty() || row[end - 1].equals("-"))) end--;
        return String.join("\t", java.util.Arrays.copyOfRange(row, from, end));
    }

    private static Set<String> auditList(String resource) throws IOException {
        Set<String> out = new java.util.TreeSet<>();
        try (InputStream in = Mc1201TablesAuditTest.class.getResourceAsStream(resource)) {
            for (String l : lines(in)) out.add(l.strip());
        }
        return out;
    }

    /**
     * Two rows of one call table for the same owner+name+desc that go to different helpers: the loader keeps the last ({@code Mc1201Tables} reads
     * {@code mc-calls.tsv} then {@code lib-calls.tsv} into one map; {@code ForgeApiRewrites1201} reads {@code forge-call-rewrites.tsv} the same way), so the
     * other is dead, and whoever wrote it believes a call works that the live row handles differently (two lanes fixing the same gap). The duplicates of
     * 2026-12-18 are frozen in {@code legacyconnector/audit/call-row-duplicates-baseline.txt}; that list may only shrink.
     */
    @Test
    void callRowsOfOneKeyGoToOneHelper() throws IOException {
        Set<String> found = new java.util.TreeSet<>();
        try (var stages = Files.list(FORWARD)) {
            for (Path stage : stages.filter(Files::isDirectory).sorted().toList()) {
                Map<String, Map<String, Set<String>>> mc = new HashMap<>();   // key -> target -> tables
                for (String table : List.of("mc-calls.tsv", "lib-calls.tsv")) {
                    for (String[] r : stageRows(stage, table)) {
                        if (r.length < 4) continue;
                        mc.computeIfAbsent(r[0] + " " + r[1] + " " + r[2], k -> new java.util.LinkedHashMap<>())
                                .computeIfAbsent(callTarget(r, 3), k -> new java.util.TreeSet<>()).add(table);
                    }
                }
                Map<String, Map<String, Set<String>>> forge = new HashMap<>();
                for (String[] r : stageRows(stage, "forge-call-rewrites.tsv")) {
                    if (r.length < 2) continue;
                    forge.computeIfAbsent(r[0], k -> new java.util.LinkedHashMap<>()).computeIfAbsent(callTarget(r, 1), k -> new java.util.TreeSet<>())
                            .add("forge-call-rewrites.tsv");
                }
                for (Map<String, Map<String, Set<String>>> keys : List.of(mc, forge)) {
                    for (var e : keys.entrySet()) {
                        if (e.getValue().size() < 2) continue;
                        Set<String> tables = new java.util.TreeSet<>();
                        e.getValue().values().forEach(tables::addAll);
                        found.add(stage.getFileName() + "\t" + String.join("+", tables) + "\t" + e.getKey());
                    }
                }
            }
        }
        Set<String> baseline = auditList("/legacyconnector/audit/call-row-duplicates-baseline.txt");
        List<String> added = found.stream().filter(k -> !baseline.contains(k)).toList();
        List<String> gone = baseline.stream().filter(k -> !found.contains(k)).toList();
        assertTrue(added.isEmpty(), "call rows of one key that go to different helpers (the loader keeps the last; keep the better one, delete the other):\n"
                + String.join("\n", added));
        assertTrue(gone.isEmpty(), "fixed duplicates still listed in call-row-duplicates-baseline.txt (remove these lines):\n" + String.join("\n", gone));
    }

    /** The class renames of one stage over all its class tables (mc-, lib-, forge-classes.tsv): a hand row wins over a generated one, as in the loader. */
    private static Map<String, String> stageClassRenames(Path stage, List<String> twice) throws IOException {
        Map<String, String> out = new HashMap<>();
        Map<String, String> fileOf = new HashMap<>();
        Set<String> hand = new HashSet<>();
        try (var tables = Files.list(stage)) {
            for (Path table : tables.filter(t -> t.getFileName().toString().endsWith("-classes.tsv")).sorted().toList()) {
                String name = table.getFileName().toString();
                for (String[] r : stageRows(stage, name)) {
                    if (r.length < 2) continue;
                    String before = fileOf.putIfAbsent(r[0], name);
                    if (twice != null && before != null && !before.equals(name)) twice.add(stage.getFileName() + ": " + r[0] + " in " + before + " and " + name);
                    boolean generated = r.length > 2 && r[2].equals("gen");
                    if (generated && hand.contains(r[0])) continue;
                    out.put(r[0], r[1]);
                    if (!generated) hand.add(r[0]);
                }
            }
        }
        return out;
    }

    /** A class renamed in two class tables of one stage (mc- and forge-classes.tsv, or a lib- table): two writers of the same rename. */
    @Test
    void noClassIsRenamedInTwoTablesOfOneStage() throws IOException {
        List<String> twice = new ArrayList<>();
        try (var stages = Files.list(FORWARD)) {
            for (Path stage : stages.filter(Files::isDirectory).sorted().toList()) stageClassRenames(stage, twice);
        }
        assertTrue(twice.isEmpty(), "classes renamed in two tables of one stage:\n" + String.join("\n", twice));
    }

    /**
     * Stage A1 (1.16.5 jars) and stage A2 (1.17.1 jars) rename the same old class to different targets: one of them is usually stale (a generated A2
     * row that A1 corrected by hand for 1.16.5 jars only, leaving 1.17.1 jars with the wrong class). A difference that is right (the two Forge versions
     * differ) is listed with its reason in {@code legacyconnector/audit/class-row-stage-waivers.txt}.
     */
    @Test
    void stagesA1AndA2RenameAClassAlike() throws IOException {
        Map<String, String> a1 = stageClassRenames(FORWARD.resolve(ForwardStage.A1_1165.dir()), null);
        Map<String, String> a2 = stageClassRenames(FORWARD.resolve(ForwardStage.A2_1171.dir()), null);
        Set<String> waived = new HashSet<>();
        for (String l : auditList("/legacyconnector/audit/class-row-stage-waivers.txt")) waived.add(l.split("\t")[0]);
        List<String> bad = new ArrayList<>();
        Set<String> differing = new HashSet<>();
        for (var e : a1.entrySet()) {
            String other = a2.get(e.getKey());
            if (other == null || other.equals(e.getValue())) continue;
            differing.add(e.getKey());
            if (!waived.contains(e.getKey())) bad.add(e.getKey() + ": 1.16.5 -> " + e.getValue() + ", 1.17.1 -> " + other);
        }
        List<String> stale = waived.stream().filter(w -> !differing.contains(w)).sorted().toList();
        assertTrue(bad.isEmpty(), "classes stages A1 and A2 rename differently (fix the stale row or waive it with a reason):\n" + String.join("\n", bad));
        assertTrue(stale.isEmpty(), "waivers in class-row-stage-waivers.txt that no longer differ (remove them):\n" + String.join("\n", stale));
    }

    @Test
    void standInSupersMatchTheSources() throws java.io.IOException {
        List<String> bad = standInRowsWrong("1.20.1", List.of("mc-classes.tsv"), "org/kylebeep/legacyconnector/v1_20_1/migrate/");
        // forward stage C (1.19.2): stand-ins of its own package, named by its Minecraft and library class tables
        bad.addAll(standInRowsWrong("1.19.2", List.of("mc-classes.tsv", "lib-classes.tsv"), "org/kylebeep/legacyconnector/v1_19_2/"));
        // forward stage B (1.18.2): stand-ins of its own package, named by its Minecraft and Forge class tables
        bad.addAll(standInRowsWrong("1.18.2", List.of("mc-classes.tsv", "forge-classes.tsv"), "org/kylebeep/legacyconnector/v1_18_2/"));
        // forward stage A1 (1.16.5): stand-ins of its own package, named by its Minecraft and Forge class tables
        bad.addAll(standInRowsWrong("1.16.5", List.of("mc-classes.tsv", "forge-classes.tsv"), "org/kylebeep/legacyconnector/v1_16_5/"));
        // forward stage Y0 (1.13.2): stand-ins of its own package
        bad.addAll(standInRowsWrong("1.13.2", List.of("mc-classes.tsv", "forge-classes.tsv"), "org/kylebeep/legacyconnector/v1_13_2/"));
        // forward stage Z0 (1.14.4): stand-ins of its own package
        bad.addAll(standInRowsWrong("1.14.4", List.of("mc-classes.tsv", "forge-classes.tsv"), "org/kylebeep/legacyconnector/v1_14_4/"));
        // forward stage A0 (1.15.2): stand-ins of its own package
        bad.addAll(standInRowsWrong("1.15.2", List.of("mc-classes.tsv", "forge-classes.tsv"), "org/kylebeep/legacyconnector/v1_15_2/"));
        assertTrue(bad.isEmpty(), "stand-in-supers.tsv rows missing or wrong (expected rows):\n" + String.join("\n", bad));
    }

    private static List<String> standInRowsWrong(String dir, List<String> files, String mig) throws java.io.IOException {
        Path tables = Path.of("src", "main", "resources", "legacyconnector", "forward", dir);
        java.util.Set<String> targets = new java.util.TreeSet<>();
        for (String f : files) {
            for (String l : java.nio.file.Files.readAllLines(tables.resolve(f))) {
                String[] p = l.split("\t");
                if (!l.startsWith("#") && p.length >= 2 && p[1].startsWith(mig) && !p[1].contains("$")) targets.add(p[1]);
            }
        }
        java.util.Map<String, String> table = Mc1201Hierarchy.standInSupers();
        java.util.regex.Pattern decl = java.util.regex.Pattern.compile(
                "(?m)^public\\s+(?:abstract\\s+|final\\s+|sealed\\s+)*(class|enum|interface|record)\\s+(\\w+)(?:<[^>{]*>)?(?:\\([^)]*\\))?\\s*(?:extends\\s+([\\w.$]+)(?:<[^{]*?>)?)?");
        java.util.List<String> bad = new java.util.ArrayList<>();
        for (String t : targets) {
            Path src = SRC.resolve(t + ".java");
            if (!java.nio.file.Files.exists(src)) continue;
            String text = java.nio.file.Files.readString(src);
            var m = decl.matcher(text);
            if (!m.find()) {
                bad.add(t + ": no class declaration found");
                continue;
            }
            String expected = switch (m.group(1)) {
                case "enum" -> "java/lang/Enum";
                case "record" -> "java/lang/Record";
                case "interface" -> "java/lang/Object";
                default -> {
                    String name = m.group(3);
                    if (name == null) yield "java/lang/Object";
                    // a nested class of an imported class (BiomeGenerationSettings.Builder)
                    int dot = name.indexOf('.');
                    if (dot > 0 && Character.isUpperCase(name.charAt(0))) {
                        var outer = java.util.regex.Pattern.compile("(?m)^import\\s+([\\w.]+\\." + java.util.regex.Pattern.quote(name.substring(0, dot)) + ");").matcher(text);
                        if (outer.find()) yield outer.group(1).replace('.', '/') + name.substring(dot).replace('.', '$');
                    }
                    if (name.contains(".")) yield name.replace('.', '/');
                    var imp = java.util.regex.Pattern.compile("(?m)^import\\s+([\\w.]+\\." + java.util.regex.Pattern.quote(name) + ");").matcher(text);
                    if (imp.find()) yield imp.group(1).replace('.', '/');
                    String pkg = t.substring(0, t.lastIndexOf('/') + 1);
                    yield java.nio.file.Files.exists(SRC.resolve(pkg + name + ".java")) ? pkg + name : "java/lang/" + name;
                }
            };
            if (!expected.equals(table.get(t))) bad.add(t + "\t" + expected + "   (table: " + table.get(t) + ")");
        }
        return bad;
    }

    /** Compiled classes of the runtime (the root project's javac output); the descriptor check below is skipped when they were not built. */
    private static final Path CLASSES = Path.of("..", "build", "classes", "java", "main");

    /**
     * A helper row's method must exist with the descriptor the rewrite calls: the row's own, else the call's descriptor with the receiver first
     * (an instance call) or unchanged (a static call). A name match alone let a row whose owner is an interface call a helper overload that only
     * took the class (a missing member at run time).
     */
    @Test
    void helperRowsPointAtHelperMethodsWithTheirDescriptor() throws IOException {
        // reported as skipped, not passed: a tree without the compiled runtime classes (a worktree without Gradle) checks nothing here
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(CLASSES), "no compiled runtime classes");
        Map<String, String> cm = classMap();
        Map<String, Set<String>> methods = new HashMap<>();
        List<String> bad = new ArrayList<>();
        for (String[] r : rows("mc-calls.tsv")) {
            String helper = r[3];
            if (helper.startsWith("=") || helper.equals("-") || r[1].equals("<init>")) continue;
            String cls = helper.contains("/") ? helper : "org/kylebeep/legacyconnector/v1_20_1/migrate/" + helper;
            Set<String> declared = methods.computeIfAbsent(cls, c -> {
                Path f = CLASSES.resolve(c + ".class");
                if (!Files.exists(f)) return null;
                Set<String> out = new HashSet<>();
                try {
                    new org.objectweb.asm.ClassReader(Files.readAllBytes(f)).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
                        @Override
                        public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                            if ((access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0) out.add(name + desc);
                            return null;
                        }
                    }, org.objectweb.asm.ClassReader.SKIP_CODE);
                } catch (IOException e) {
                    return null;
                }
                return out;
            });
            if (declared == null) continue;
            String method = r[4].equals("-") ? r[1] : r[4];
            String key = r[1] + r[2];
            if (r.length > 5 && r[5].startsWith("(")) {
                if (!declared.contains(method + r[5])) bad.add(key + " -> " + helper + "." + method + r[5]);
                continue;
            }
            String owner = cm.getOrDefault(r[0], r[0]);
            String desc = mapDesc(r[2].replace("@special", "").replace("@default", "").replace("@virtual", "").replace("@own", "").replace("@static", ""), cm);
            if (!declared.contains(method + "(L" + owner + ";" + desc.substring(1)) && !declared.contains(method + desc)) {
                bad.add(key + " -> " + helper + "." + method + " (neither (L" + owner + ";" + desc.substring(1) + " nor " + desc + ")");
            }
        }
        assertTrue(bad.isEmpty(), "mc-calls.tsv helper rows without a helper method of the descriptor the rewrite calls:\n" + String.join("\n", bad));
    }

    /**
     * A {@code self:Helper.method:Interface} bridge row of any stage: the generated 1.21.1 method calls the static helper with the receiver as Object,
     * then every new parameter, where a parameter type outside net/minecraft, com/mojang and java is passed as Object (Mc1201Migration.viaInterface).
     * The helper must declare exactly that descriptor; a helper typed with a NeoForge class (Forge 43 model geometries) was never reached.
     */
    @Test
    void selfBridgeRowsPointAtHelperMethodsWithTheCalledDescriptor() throws IOException {
        // reported as skipped, not passed: a tree without the compiled runtime classes (a worktree without Gradle) checks nothing here
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(CLASSES), "no compiled runtime classes");
        List<String> bad = new ArrayList<>();
        for (ForwardStage stage : ForwardStage.ALL) for (String table : List.of("mc-bridges.tsv", "lib-bridges.tsv")) {
            try (InputStream in = stage.open(table)) {
                if (in == null) continue;
                for (String l : lines(in)) {
                    String[] r = l.split("\t", -1);
                    if (r.length < 7 || !r[6].startsWith("self:")) continue;
                    String[] parts = r[6].split(":");
                    int dot = parts[1].lastIndexOf('.');
                    String cls = parts[1].substring(0, dot);
                    cls = cls.contains("/") ? cls : "org/kylebeep/legacyconnector/v1_20_1/migrate/" + cls;
                    StringBuilder desc = new StringBuilder("(Ljava/lang/Object;");
                    for (org.objectweb.asm.Type a : org.objectweb.asm.Type.getArgumentTypes(r[4])) {
                        String n = a.getSort() == org.objectweb.asm.Type.OBJECT ? a.getInternalName() : "";
                        boolean known = a.getSort() != org.objectweb.asm.Type.OBJECT || n.startsWith("net/minecraft/") || n.startsWith("com/mojang/") || n.startsWith("java/");
                        desc.append(known ? a.getDescriptor() : "Ljava/lang/Object;");
                    }
                    desc.append(')').append(org.objectweb.asm.Type.getReturnType(r[4]).getDescriptor());
                    Set<String> declared = staticMethods(cls);
                    if (declared != null && !declared.contains(parts[1].substring(dot + 1) + desc)) {
                        bad.add(stage.dir() + "/" + table + ": " + r[0] + "." + r[3] + r[4] + " -> " + cls + "." + parts[1].substring(dot + 1) + desc);
                    }
                }
            }
        }
        assertTrue(bad.isEmpty(), "self: bridge rows whose helper lacks the descriptor the generated method calls:\n" + String.join("\n", bad));
    }

    /**
     * The helper tokens of {@code =args} rows ({@code Class.method@...}, also the {@code ;post} hook) name a class of the layer: a bare class name is the
     * 1.20.1 helper package at run time (Mc1201Migration.rewriteArgs), whatever stage the row is in; a stage helper needs its full name.
     */
    @Test
    void argsRowHelpersNameExistingClasses() throws IOException {
        // reported as skipped, not passed: a tree without the compiled runtime classes (a worktree without Gradle) checks nothing here
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(CLASSES), "no compiled runtime classes");
        List<String> bad = new ArrayList<>();
        for (ForwardStage stage : ForwardStage.ALL) {
            for (String file : new String[] {"mc-calls.tsv", "lib-calls.tsv", "forge-call-rewrites.tsv"}) {
                try (InputStream in = stage.open(file)) {
                    if (in == null) continue;
                    for (String l : lines(in)) {
                        String[] r = l.split("\t", -1);
                        if (r.length < 5 || !r[3].startsWith("=args")) continue;
                        for (String tok : r[4].split("[,;]")) {
                            int at = tok.indexOf('@');
                            if (at < 0) continue;
                            String helper = tok.substring(0, at).strip();
                            int dot = helper.lastIndexOf('.');
                            if (dot < 0) continue;
                            String cls = helper.substring(0, dot);
                            cls = cls.contains("/") ? cls : "org/kylebeep/legacyconnector/v1_20_1/migrate/" + cls;
                            if (!cls.startsWith("org/kylebeep/") && !cls.startsWith("legacyconnector/")) continue;
                            if (!Files.exists(CLASSES.resolve(cls + ".class"))) bad.add(stage.dir() + "/" + file + ": " + r[0] + "." + r[1] + " -> " + cls);
                        }
                    }
                }
            }
        }
        assertTrue(bad.isEmpty(), "=args helper tokens naming no class of the layer:\n" + String.join("\n", bad));
    }

    /**
     * A helper token of an {@code =args} row ({@code Class.method@a+b}) is called with the old arguments' exact types and must answer the new
     * parameter's type (Mc1201Migration.rewriteArgs): a helper declared with Object parameters is a missing method at run time. Every stage's rows are
     * checked; the types of an earlier stage's row are mapped through its own and every later stage's class table, as the later stages remap the call.
     */
    @Test
    void argsRowHelpersHaveTheCalledDescriptor() throws IOException {
        // reported as skipped, not passed: a tree without the compiled runtime classes (a worktree without Gradle) checks nothing here
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(CLASSES), "no compiled runtime classes");
        List<String> bad = new ArrayList<>();
        List<ForwardStage> stages = ForwardStage.ALL;
        for (int si = 0; si < stages.size(); si++) {
        List<Map<String, String>> maps = new ArrayList<>();
        // the stages of 1.20.2 and later go straight to the host: no jar passes from one stage into one of them
        for (ForwardStage later : stages.subList(si, stages.size())) {
            if (later == stages.get(si) || !org.kylebeep.legacyconnector.loader.Mc120xJars.isRelease(later.source())) maps.add(stageClassMap(later));
        }
        List<String[]> stageRows = new ArrayList<>();
        try (InputStream in = stages.get(si).open("mc-calls.tsv")) {
            if (in == null) continue;
            for (String l : lines(in)) stageRows.add(l.split("\t", -1));
        }
        for (String[] r : stageRows) {
            if (r.length < 6 || !r[3].equals("=args") || !r[5].startsWith("(")) continue;
            org.objectweb.asm.Type[] old = org.objectweb.asm.Type.getArgumentTypes(mapThrough(r[2].replace("@special", "").replace("@default", "").replace("@virtual", "").replace("@own", "").replace("@static", ""), maps));
            org.objectweb.asm.Type[] now = org.objectweb.asm.Type.getArgumentTypes(mapThrough(r[5], maps.subList(1, maps.size())));   // the new descriptor is already in this stage's target names
            String[] toks = r[4].split(";", 2)[0].split(",");
            for (int j = 0; j < toks.length && j < now.length; j++) {
                String tok = toks[j].strip();
                int at = tok.indexOf('@');
                if (at < 0 || tok.substring(at + 1).startsWith("this")) continue;
                String helper = tok.substring(0, at);
                int dot = helper.lastIndexOf('.');
                String cls = helper.substring(0, dot);
                cls = cls.contains("/") ? cls : "org/kylebeep/legacyconnector/v1_20_1/migrate/" + cls;
                StringBuilder desc = new StringBuilder("(");
                if (!tok.substring(at + 1).isEmpty()) for (String a : tok.substring(at + 1).split("\\+")) desc.append(old[Integer.parseInt(a)].getDescriptor());
                desc.append(')').append(now[j].getDescriptor());
                Set<String> declared = staticMethods(cls);
                if (declared != null && !declared.contains(helper.substring(dot + 1) + desc))
                    bad.add(stages.get(si).dir() + ": " + r[0] + "." + r[1] + r[2] + " -> " + cls + "." + helper.substring(dot + 1) + desc);
            }
        }
        }
        assertTrue(bad.isEmpty(), "=args helper tokens without a helper of the descriptor the rewrite calls:\n" + String.join("\n", bad));
    }

    private static Map<String, String> stageClassMap(ForwardStage stage) throws IOException {
        Map<String, String> m = new HashMap<>();
        try (InputStream in = stage.open("mc-classes.tsv")) {
            if (in == null) return m;
            for (String l : lines(in)) {
                String[] r = l.split("\t", -1);
                if (r.length >= 2) m.put(r[0], r[1]);
            }
        }
        return m;
    }

    private static String mapThrough(String desc, List<Map<String, String>> maps) {
        for (Map<String, String> m : maps) desc = mapDesc(desc, m);
        return desc;
    }

    private static Set<String> staticMethods(String cls) {
        Path f = CLASSES.resolve(cls + ".class");
        if (!Files.exists(f)) return null;
        Set<String> out = new HashSet<>();
        try {
            new org.objectweb.asm.ClassReader(Files.readAllBytes(f)).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
                @Override
                public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    if ((access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0) out.add(name + desc);
                    return null;
                }
            }, org.objectweb.asm.ClassReader.SKIP_CODE);
        } catch (IOException e) {
            return null;
        }
        return out;
    }

    /** The loader's list of the layer's abstract facade events (Subscribers1201) is every facade event class declared abstract. */
    @Test
    void theLayersAbstractEventsAreAllListed() throws java.io.IOException {
        Path facade = SRC.resolve("legacyconnector/v1_20_1");
        java.util.regex.Pattern decl = java.util.regex.Pattern.compile("(?m)^public abstract class (\\w+) extends (?:net\\.neoforged\\.bus\\.api\\.)?Event\\b");
        java.util.Set<String> found = new java.util.TreeSet<>();
        try (var files = java.nio.file.Files.walk(facade)) {
            for (Path f : (Iterable<Path>) files.filter(x -> x.toString().endsWith(".java"))::iterator) {
                var m = decl.matcher(java.nio.file.Files.readString(f));
                if (m.find()) found.add(SRC.relativize(f).toString().replace('\\', '/').replaceAll("\\.java$", ""));
            }
        }
        assertTrue(!found.isEmpty(), "no abstract facade event found under " + facade);
        org.junit.jupiter.api.Assertions.assertEquals(found, new java.util.TreeSet<>(Subscribers1201.LAYER_ABSTRACT_EVENTS));
    }

    /**
     * Stage B0's tables are written from stage A2's by {@code tools/gen_forward_1181.py}: a 1.18.1 jar does not run stage A2, and nobody keeps the
     * copies by hand.
     */
    private static boolean generatedCopy(ForwardStage earlier, ForwardStage later) {
        return earlier.dir().equals("1.17.1") && later.dir().equals("1.18.1");
    }

    /** A Forge jar passes the earlier stage and never the later one, Fabric's: its copy of a row makes the earlier one no copy (the 1.17.1 tag fields). */
    private static boolean fabricOnly(ForwardStage earlier, ForwardStage later) {
        return later.dir().startsWith("fabric-") && !earlier.dir().startsWith("fabric-");
    }

    /**
     * The in-place chain merges its stages (calls and fields: the earliest stage wins a key; bridges: every stage's are added), and every chain that
     * holds a stage holds every later one. A row the next stage with the same key repeats, or a bridge a later stage repeats, is a copy to keep in step
     * by hand: put a row in the newest stage whose source still has the shape (it then applies to that source and every older one);
     * {@code tools/dev/dedup_forward_tables.py --apply} removes such copies.
     */
    @Test
    void noForwardStageRepeatsARowOfALaterStage() {
        List<ForwardStage> stages = ForwardStage.ALL;
        List<Mc1201Tables> loaded = new ArrayList<>();
        // a stage that shares another's tables (1.19.3, 1.19.4: stage C's) is judged by the rows of its own folder
        for (ForwardStage s : stages) loaded.add(Mc1201Tables.load(new ForwardStage(s.source(), s.target(), s.dir(), s.helperPackage(), null)));
        // a side entry (1.16.1: no stage leads into it) is passed by its own jars only, so its copy of an earlier stage's row is needed there as well
        boolean[] side = new boolean[stages.size()];
        for (int j = 1; j < stages.size(); j++) {
            String source = stages.get(j).source();
            side[j] = !source.startsWith("fabric-") && stages.stream().noneMatch(s -> s.target().equals(source));
        }
        List<String> copies = new ArrayList<>();
        for (int i = 0; i < stages.size(); i++) {
            Mc1201Tables here = loaded.get(i);
            for (var e : here.calls.entrySet()) {
                for (int j = i + 1; j < stages.size(); j++) {
                    if (generatedCopy(stages.get(i), stages.get(j))) continue;
                    Object later = loaded.get(j).calls.get(e.getKey());
                    if (later == null || side[j] || later.equals(e.getValue()) && fabricOnly(stages.get(i), stages.get(j))) continue;
                    if (later.equals(e.getValue())) copies.add(stages.get(i).dir() + " mc-calls " + e.getKey() + " (also " + stages.get(j).dir() + ")");
                    break;
                }
            }
            for (var e : here.fields.entrySet()) {
                for (int j = i + 1; j < stages.size(); j++) {
                    if (generatedCopy(stages.get(i), stages.get(j))) continue;
                    Object later = loaded.get(j).fields.get(e.getKey());
                    if (later == null || side[j] || later.equals(e.getValue()) && fabricOnly(stages.get(i), stages.get(j))) continue;
                    if (later.equals(e.getValue())) copies.add(stages.get(i).dir() + " mc-fields " + e.getKey() + " (also " + stages.get(j).dir() + ")");
                    break;
                }
            }
            for (Mc1201Tables.Bridge b : here.bridges) {
                for (int j = i + 1; j < stages.size(); j++) {
                    if (!side[j] && !generatedCopy(stages.get(i), stages.get(j)) && !fabricOnly(stages.get(i), stages.get(j)) && loaded.get(j).bridges.contains(b)) {
                        copies.add(stages.get(i).dir() + " mc-bridges " + b.owner() + "." + b.oldName() + b.oldDesc() + " (also " + stages.get(j).dir() + ")");
                        break;
                    }
                }
            }
        }
        assertTrue(copies.isEmpty(), copies.size() + " forward-table rows repeat a later stage's row (put a row in the newest stage whose source still has "
                + "the shape; tools/dev/dedup_forward_tables.py --apply removes the copies):\n" + String.join("\n", copies));
    }

    /**
     * A row stands in the newest stage whose source still has the member: these had their row in the 1.16.5 or 1.18.2 table only, which a newer jar never
     * passes ({@code tools/dev/audit_stage_rows.py} finds them all, but needs every version's member list).
     */
    @Test
    void aMemberALaterVersionStillHadIsAnsweredForThatVersion() {
        String[][] members = {
                {"1.20.1", "net/minecraft/world/item/SpawnEggItem.spawnsEntity(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/world/entity/EntityType;)Z"},
                {"1.20.1", "net/minecraft/world/entity/ai/attributes/AttributeMap.getDirtyAttributes()Ljava/util/Set;"},
                {"1.20.1", "net/minecraft/world/entity/player/Player.awardRecipesByKey([Lnet/minecraft/resources/ResourceLocation;)V"},
                {"1.20.1", "net/minecraft/client/multiplayer/MultiPlayerGameMode.hasFarPickRange()Z"},
                {"1.19.2", "net/minecraft/util/Mth.rotWrap(D)F"},
                {"1.19.2", "net/minecraft/world/entity/animal/Rabbit.setRabbitType(I)V"},
                {"1.18.2", "net/minecraft/world/level/block/entity/BannerPattern.byHash(Ljava/lang/String;)Lnet/minecraft/world/level/block/entity/BannerPattern;"},
                {"1.17.1", "net/minecraft/server/level/ServerChunkCache.$get$generator()Lnet/minecraft/world/level/chunk/ChunkGenerator;"},
                // declared in a super type of the receiver
                {"1.17.1", "net/minecraft/world/level/Level.getBiomeName(Lnet/minecraft/core/BlockPos;)Ljava/util/Optional;"},
                {"1.17.1", "net/minecraft/core/DefaultedRegistry.fieldOf(Ljava/lang/String;)Lcom/mojang/serialization/MapCodec;"},
                // added by Forge
                {"1.20.1", "net/minecraft/world/item/ItemStack.deserializeNBT(Lnet/minecraft/nbt/CompoundTag;)V"},
        };
        for (String[] m : members) {
            for (ForwardStage s : ForwardStage.ALL) {
                if (ForwardStage.chainFrom(s.source()).stream().noneMatch(x -> x.source().equals(m[0]))) continue;
                assertTrue(Mc1201Tables.forSource(s.source()).calls.containsKey(m[1]), s.source() + " has no row for " + m[1]);
            }
        }
        assertTrue(Mc1201Tables.forSource("1.20.1").fields.containsKey("net/minecraft/sounds/SoundEvents.MUSIC_DISC_CAT:Lnet/minecraft/sounds/SoundEvent;"),
                "the music discs are holders in 1.21.1");
        assertTrue(Mc1201Tables.forSource("1.20.1").bridges.stream().anyMatch(b -> b.owner().equals("net/minecraft/client/renderer/entity/player/PlayerRenderer")
                && b.oldName().equals("setupRotations")), "a 1.20.1 mod's player renderer override is never called");
    }

    /** The class rows too: a class (and a nested one, which the outer class's row does not cover) that the later version still had. */
    @Test
    void aClassALaterVersionStillHadIsRenamedForThatVersion() {
        String[][] classes = {
                {"1.17.1", "net/minecraft/util/WeighedRandom", "v1_16_5/"},
                {"1.17.1", "net/minecraft/world/level/levelgen/surfacebuilders/SurfaceBuilder", "v1_16_5/"},
                {"1.17.1", "net/minecraft/client/CycleOption$OptionSetter", "client/CycleOption1165$OptionSetter"},
                {"1.18.2", "net/minecraft/client/gui/screens/worldselection/WorldPreset", "client/WorldPreset1165"},
                {"1.18.2", "net/minecraft/world/level/block/grower/OakTreeGrower", "OakTreeGrower1165"},
                {"1.19.2", "net/minecraft/world/entity/ai/behavior/BackUpIfTooClose", "BackUpIfTooClose1165"},
                {"1.20.1", "net/minecraft/client/renderer/entity/layers/StrayClothingLayer", "SkeletonClothingLayer"},
                {"1.20.1", "net/minecraft/network/protocol/game/ServerboundResourcePackPacket$Action", "common/ServerboundResourcePackPacket$Action"},
        };
        for (String[] c : classes) {
            String now = Mc1201Tables.forSource(c[0]).classes.get(c[1]);
            assertTrue(now != null && now.contains(c[2]), c[0] + " has " + c[1] + " as " + now);
        }
    }

    /** One erased descriptor, two meanings: the loom's list holds bare patterns up to 1.18.2 and holders from 1.19 on. */
    @Test
    void theLoomsPatternListHasEachVersionsElementType() {
        String member = "net/minecraft/client/gui/screens/inventory/LoomScreen.$get$resultBannerPatterns()Ljava/util/List;";
        assertTrue(Mc1201Tables.forSource("1.18.2").calls.get(member).helper().endsWith("/LoomShadows1182"), "1.18.2 reads Pair<BannerPattern, DyeColor>");
        for (String v : new String[] {"1.19.2", "1.20.1"})
            assertTrue(Mc1201Tables.forSource(v).calls.get(member).helper().endsWith("/LegacyLoomScreen1201"), v + " reads Pair<Holder<BannerPattern>, DyeColor>");
    }
}
