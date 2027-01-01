package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The {@code E} rows of {@code forward/1.20.1/mixin-targets.tsv} (methods the layer's mixins put back on 1.21.1 classes) against the compiled mixins:
 * each row names the put-back's access, the mixin method has exactly that access (a mod's private copy or overwrite of it is given the same one by
 * {@code Mixin1201.widenPrivateOverwrites}), and a put-back narrower than the source version's public or protected method is a static one (Mixin adds
 * no other static) whose source callers reach it through an {@code mc-calls.tsv} row. A private put-back of a public method stopped mods' direct calls
 * with IllegalAccessError and made Mixin fail on their wider overwrites of it.
 */
class EmulatedAccess1201Test {

    private static final Path FORWARD = Path.of("loader/src/main/resources/legacyconnector/forward");
    private static final List<String> CONFIGS = List.of("legacyconnector.mixins.json", "legacyconnector.compat.mixins.json",
            "legacyconnector.mixinextras.mixins.json");
    private static final Pattern NAME = Pattern.compile("\"([A-Za-z0-9_.$]+)\"");

    private record Row(String owner, String name, String desc, boolean isStatic, String access, String source) {
    }

    private static List<Row> rows() throws IOException {
        List<Row> out = new ArrayList<>();
        for (String line : Files.readAllLines(FORWARD.resolve("1.20.1/mixin-targets.tsv"), StandardCharsets.UTF_8)) {
            if (!line.startsWith("E\t")) continue;
            String[] f = line.split("\t");
            boolean isStatic = false;
            String access = null;
            String source = null;
            for (int i = 4; i < f.length; i++) {
                for (String flag : f[i].trim().split(" ")) {
                    if (flag.equals("static")) isStatic = true;
                    else if (flag.startsWith("source=")) source = flag.substring("source=".length());
                    else if (!flag.isEmpty() && !flag.equals("override")) access = flag;
                }
            }
            out.add(new Row(f[1], f[2], f[3].trim(), isStatic, access, source == null ? access : source));
        }
        return out;
    }

    /** Every mixin class of the layer's configs: target class (internal name) + method name + descriptor to the method. */
    private static Map<String, List<MethodNode>> mixinMethods() throws IOException {
        Map<String, List<MethodNode>> out = new HashMap<>();
        ClassLoader cl = EmulatedAccess1201Test.class.getClassLoader();
        for (String config : CONFIGS) {
            String json;
            try (InputStream in = cl.getResourceAsStream(config)) {
                if (in == null) continue;
                json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            Matcher pm = Pattern.compile("\"package\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
            if (!pm.find()) continue;
            String pkg = pm.group(1);
            Set<String> names = new HashSet<>();
            for (String key : List.of("mixins", "client", "server")) {
                Matcher am = Pattern.compile("\"" + key + "\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(json);
                while (am.find()) {
                    Matcher nm = NAME.matcher(am.group(1));
                    while (nm.find()) names.add(nm.group(1));
                }
            }
            for (String name : names) {
                String resource = (pkg + "." + name).replace('.', '/') + ".class";
                ClassNode node = new ClassNode();
                try (InputStream in = cl.getResourceAsStream(resource)) {
                    if (in == null) continue;
                    new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
                }
                for (String target : targets(node)) {
                    for (MethodNode m : node.methods) out.computeIfAbsent(target + "." + m.name + m.desc, k -> new ArrayList<>()).add(m);
                }
            }
        }
        return out;
    }

    private static List<String> targets(ClassNode node) {
        List<String> out = new ArrayList<>();
        for (List<AnnotationNode> list : java.util.Arrays.asList(node.invisibleAnnotations, node.visibleAnnotations)) {
            if (list == null) continue;
            for (AnnotationNode a : list) {
                if (!a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") || a.values == null) continue;
                for (int i = 0; i + 1 < a.values.size(); i += 2) {
                    Object v = a.values.get(i + 1);
                    if (!(v instanceof List<?> items)) continue;
                    for (Object item : items) {
                        if (item instanceof Type t) out.add(t.getInternalName());
                        else if (item instanceof String s) out.add(s.replace('.', '/'));
                    }
                }
            }
        }
        return out;
    }

    private static String accessOf(MethodNode m) {
        if ((m.access & Opcodes.ACC_PUBLIC) != 0) return "public";
        if ((m.access & Opcodes.ACC_PROTECTED) != 0) return "protected";
        if ((m.access & Opcodes.ACC_PRIVATE) != 0) return "private";
        return "package";
    }

    private static int rank(String access) {
        return switch (access) {
            case "public" -> 3;
            case "protected" -> 2;
            case "package" -> 1;
            default -> 0;
        };
    }

    private static Set<String> callRows() throws IOException {
        Set<String> out = new HashSet<>();
        try (var dirs = Files.list(FORWARD)) {
            for (Path dir : dirs.toList()) {
                Path calls = dir.resolve("mc-calls.tsv");
                if (!Files.isRegularFile(calls)) continue;
                for (String line : Files.readAllLines(calls, StandardCharsets.UTF_8)) {
                    if (line.startsWith("#") || line.isBlank()) continue;
                    String[] f = line.split("\t");
                    if (f.length >= 3) out.add(f[0] + "." + f[1] + f[2]);
                }
            }
        }
        return out;
    }

    @Test
    void everyPutBackHasItsRowsAccessAndIsNoNarrowerThanItsSource() throws IOException {
        List<Row> rows = rows();
        Map<String, List<MethodNode>> methods = mixinMethods();
        Set<String> calls = callRows();
        List<String> problems = new ArrayList<>();
        for (Row r : rows) {
            String key = r.owner() + "." + r.name() + r.desc();
            if (r.access() == null) {
                problems.add(key + ": the row names no access (public, protected, package, private or layer)");
                continue;
            }
            List<MethodNode> found = methods.getOrDefault(key, List.of());
            if (found.isEmpty()) {
                problems.add(key + ": no mixin of the layer declares it");
                continue;
            }
            if (r.access().equals("layer")) continue;
            for (MethodNode m : found) {
                String compiled = accessOf(m);
                if (!compiled.equals(r.access())) problems.add(key + ": the mixin declares it " + compiled + ", the row says " + r.access());
                if (((m.access & Opcodes.ACC_STATIC) != 0) != r.isStatic()) problems.add(key + ": static in the mixin and in the row differ");
                // Mixin refuses a non-private static method of a mixin class at apply time (InvalidMixinException, the class fails to load)
                if ((m.access & Opcodes.ACC_STATIC) != 0 && (m.access & Opcodes.ACC_PRIVATE) == 0)
                    problems.add(key + ": a static put-back must be private (Mixin adds no other static; give it source=<access> and an mc-calls row)");
            }
            if (rank(r.access()) < rank(r.source()) && rank(r.source()) >= 2) {
                if (!r.isStatic()) problems.add(key + ": " + r.access() + " but " + r.source() + " in the source version (mods call and overwrite it)");
                else if (!calls.contains(key)) problems.add(key + ": a " + r.source() + " static put-back (private: Mixin adds no other static) without an mc-calls row for mods' calls");
            }
        }
        assertTrue(problems.isEmpty(), "E rows of forward/1.20.1/mixin-targets.tsv:\n" + String.join("\n", problems));
        assertTrue(rows.size() > 40, "E rows read: " + rows.size());
    }
}
