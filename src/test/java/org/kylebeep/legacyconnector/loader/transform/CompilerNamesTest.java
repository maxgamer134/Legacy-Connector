package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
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
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

/**
 * Names the compiler made ({@code val$data}, {@code lambda$static$3}, {@code access$100}, {@code Util$10}) in our tables and mixins are names of the game
 * players run. A build on a developer's computer recompiles Minecraft and gets some of them differently, a build with {@code CI=true} uses the original
 * class files; {@code compiler-names.tsv} lists the differences, so a wrong name is found with either game.
 */
class CompilerNamesTest {
    private static final Map<String, ClassNode> GAME = new HashMap<>();

    private static ClassNode game(String name) {
        return GAME.computeIfAbsent(name, n -> {
            try (var in = CompilerNamesTest.class.getClassLoader().getResourceAsStream(n + ".class")) {
                if (in == null) return null;
                ClassNode node = new ClassNode();
                new ClassReader(in).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                return node;
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    /** Whether the tests run on the original class files. */
    private static boolean original() {
        return game("net/minecraft/Util$10") != null;
    }

    private static boolean declares(ClassNode c, char kind, String name, String desc) {
        return kind == 'f' ? c.fields.stream().anyMatch(f -> f.name.equals(name) && (desc == null || f.desc.equals(desc)))
                : c.methods.stream().anyMatch(m -> m.name.equals(name) && (desc == null || m.desc.equals(desc)));
    }

    /** What is wrong with a name given for a member of a game class, or null. */
    private static String fault(String owner, char kind, String name) {
        ClassNode c = game(owner);
        if (c == null) return null;   // another mod's class
        boolean players = false, recompiled = false;
        String there = name;
        for (var n : CompilerNames1201.all().getOrDefault(owner, List.of())) {
            if (n.kind() != kind) continue;
            if (n.original().equals(name)) {
                players = true;
                if (!original()) there = n.recompiled();
            }
            if (n.recompiled().equals(name)) recompiled = true;
        }
        if (recompiled && !players) return "only the recompiled game has it";
        return there.equals("-") || declares(c, kind, there, null) ? null : "the game has no such member";
    }

    private static boolean compilerMade(String name) {
        return name.startsWith("val$") || name.startsWith("this$") || name.startsWith("lambda$") || name.startsWith("access$");
    }

    @Test
    void theListFitsTheGame() {
        List<String> bad = new ArrayList<>();
        for (var names : CompilerNames1201.all().values()) for (var n : names) {
            String has = original() ? n.original() : n.recompiled(), not = original() ? n.recompiled() : n.original();
            ClassNode c = game(n.owner());
            if (n.kind() == 'c') {
                if (c == null != has.equals("-")) bad.add(n.toString());
                continue;
            }
            if (c == null || !has.equals("-") && !declares(c, n.kind(), has, n.desc())) bad.add(n.toString());
            // a name the other form has for another member is listed there itself
            else if (!not.equals("-") && declares(c, n.kind(), not, n.desc()) && names.stream().noneMatch(o -> o.kind() == n.kind()
                    && o.desc().equals(n.desc()) && (original() ? o.original() : o.recompiled()).equals(not))) bad.add(n.toString());
        }
        assertEquals(List.of(), bad, "compiler-names.tsv is not of this NeoForge build: run tools/gen_compiler_names.py");
    }

    /** The index holds every captured local of the running game, under the players' name. */
    @Test
    void theIndexHasThePlayersCapturedLocals() {
        List<String> bad = new ArrayList<>();
        int seen = 0;
        for (var e : CompilerNames1201.all().entrySet()) {
            ClassNode c = game(e.getKey());
            var index = McMembers1201.get(e.getKey());
            if (c == null || index == null) continue;
            for (var f : c.fields) {
                if (!f.name.startsWith("val$")) continue;
                String field = f.name + ":" + f.desc;
                if (!original()) field = CompilerNames1201.playersField(e.getKey(), field);
                if (e.getValue().stream().anyMatch(n -> n.kind() == 'f' && (n.original().equals("-") || n.recompiled().equals("-")))) continue;
                seen++;
                if (!index.fields().contains(field)) bad.add(e.getKey() + "." + field);
            }
        }
        assertTrue(seen > 200, "only " + seen + " captured locals looked at");
        assertEquals(List.of(), bad);
    }

    @Test
    void theTablesNameWhatPlayersHave() throws IOException {
        TreeSet<String> bad = new TreeSet<>();
        int seen = 0;
        for (ForwardStage stage : ForwardStage.ALL) {
            try (var in = stage.open("mc-members.tsv")) {
                if (in == null) continue;
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String l = r.readLine(); l != null; l = r.readLine()) {
                    String[] f = l.split("\t", -1);
                    if (l.startsWith("#") || f.length < 4 || !compilerMade(f[3])) continue;
                    seen++;
                    String fault = fault(f[0], f[2].startsWith(":") ? 'f' : 'm', f[3]);
                    // an earlier stage's row may lead to a name of the version in between, which 1.21.1 has in neither form
                    if (fault != null && (stage == ForwardStage.D_1201 || fault.startsWith("only"))) bad.add(stage.dir() + " " + f[0] + "." + f[1] + " -> " + f[3] + ": " + fault);
                }
            }
        }
        assertTrue(seen > 0);
        assertEquals(new TreeSet<String>(), bad);
    }

    @Test
    void theMixinsNameWhatPlayersHave() throws Exception {
        Path classes = Path.of(org.kylebeep.legacyconnector.LegacyConnector.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        assertTrue(Files.isDirectory(classes), classes.toString());
        TreeSet<String> bad = new TreeSet<>();
        Set<String> seen = new HashSet<>();
        try (Stream<Path> files = Files.walk(classes)) {
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().replace('\\', '/').contains("/mixin") && f.toString().endsWith(".class"))::iterator) {
                ClassNode n = new ClassNode();
                new ClassReader(Files.readAllBytes(p)).accept(n, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                Set<String> targets = new HashSet<>();
                for (AnnotationNode a : annotations(n.visibleAnnotations, n.invisibleAnnotations)) {
                    if (!a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") || a.values == null) continue;
                    for (int i = 1; i < a.values.size(); i += 2) if (a.values.get(i) instanceof List<?> l) for (Object o : l) {
                        if (o instanceof Type t) targets.add(t.getInternalName());
                        else if (o instanceof String s) targets.add(s.replace('.', '/'));
                    }
                }
                Map<String, Character> names = new HashMap<>();
                for (var f : n.fields) {
                    if (compilerMade(f.name) && annotations(f.visibleAnnotations, f.invisibleAnnotations).stream().anyMatch(a -> a.desc.endsWith("/Shadow;"))) names.put(f.name, 'f');
                }
                for (var m : n.methods) for (AnnotationNode a : annotations(m.visibleAnnotations, m.invisibleAnnotations)) {
                    int at = a.values == null ? -1 : a.values.indexOf("method");
                    if (at >= 0 && a.values.get(at + 1) instanceof List<?> l) for (Object o : l) {
                        String name = o.toString().split("\\(")[0];
                        if (compilerMade(name) && !name.contains("*")) names.put(name, 'm');
                    }
                }
                for (String target : targets) for (var name : names.entrySet()) {
                    if (game(target) == null) continue;
                    seen.add(name.getKey());
                    String fault = fault(target, name.getValue(), name.getKey());
                    if (fault != null) bad.add(n.name.substring(n.name.lastIndexOf('/') + 1) + ": " + target + "." + name.getKey() + ": " + fault);
                }
            }
        }
        assertTrue(seen.size() > 5, "only " + seen);
        assertEquals(new TreeSet<String>(), bad);
    }

    private static List<AnnotationNode> annotations(List<AnnotationNode> visible, List<AnnotationNode> invisible) {
        return Stream.of(visible, invisible).filter(java.util.Objects::nonNull).flatMap(List::stream).toList();
    }
}
