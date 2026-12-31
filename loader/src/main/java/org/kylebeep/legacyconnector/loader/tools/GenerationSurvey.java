package org.kylebeep.legacyconnector.loader.tools;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.jar.JarFile;
import org.kylebeep.legacyconnector.loader.transform.GenerationState;
import org.kylebeep.legacyconnector.loader.transform.GenerationTable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/** What the generation code of translated jars keeps between two calls ({@link GenerationState}), one line per entry point: {@code <list: a name, a tab and the path of a translated jar in each line> <out.tsv>}. */
public final class GenerationSurvey {
    private GenerationSurvey() {}

    /** Classes on the class path: those of the layer's own world generation are followed like the jar's. */
    public static final class ClassPath implements GenerationState.Code {
        private final Map<String, Optional<ClassNode>> known = new HashMap<>();

        private ClassNode load(String name) {
            return known.computeIfAbsent(name, n -> {
                try (InputStream in = GenerationSurvey.class.getClassLoader().getResourceAsStream(n + ".class")) {
                    if (in == null) return Optional.empty();
                    ClassNode c = new ClassNode();
                    new ClassReader(in).accept(c, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    return Optional.of(c);
                } catch (IOException | RuntimeException e) {
                    return Optional.empty();
                }
            }).orElse(null);
        }

        @Override
        public ClassNode get(String name) {
            return GenerationTable.followed(name) ? load(name) : null;
        }

        @Override
        public List<String> parents(String name) {
            ClassNode c = load(name);
            if (c == null) return null;
            List<String> out = new ArrayList<>(c.interfaces);
            if (c.superName != null) out.add(0, c.superName);
            return out;
        }
    }

    public static void main(String[] args) throws IOException {
        List<String> jars = Files.readAllLines(Path.of(args[0]), StandardCharsets.UTF_8);
        ClassPath code = new ClassPath();
        int entries = 0, free = 0;
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Path.of(args[1]), StandardCharsets.UTF_8))) {
            out.println("jar\tentry\tfree\tshared\town scratch\tstatic scratch\tonce\trunning randoms\treads");
            for (String line : jars) {
                String[] parts = line.split("\t");
                String label = parts[0];
                Path jar = Path.of(parts[1]);
                List<ClassNode> classes = new ArrayList<>();
                try (JarFile f = new JarFile(jar.toFile())) {
                    for (var e : java.util.Collections.list(f.entries())) {
                        if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
                        try (InputStream in = f.getInputStream(e)) {
                            ClassNode c = new ClassNode();
                            new ClassReader(in).accept(c, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                            classes.add(c);
                        } catch (RuntimeException broken) {
                            // not a class
                        }
                    }
                }
                int here = 0, freeHere = 0;
                long start = System.nanoTime();
                List<GenerationState.Verdict> all = GenerationTable.verdicts(classes, code);
                for (GenerationState.Verdict v : all) {
                    here++;
                    if (v.free()) freeHere++;
                    out.println(label + "\t" + v.root() + "\t" + v.free() + "\t" + v.shared() + "\t" + v.own() + "\t" + v.statics() + "\t" + v.once() + "\t" + v.running() + "\t" + v.reads());
                }
                entries += here;
                free += freeHere;
                if (here > 0) System.out.println(label + ": " + freeHere + " of " + here + " entry points free, " + (System.nanoTime() - start) / 1_000_000 + " ms");
            }
        }
        System.out.println("GENERATION SURVEY " + jars.size() + " jars, " + entries + " entry points, " + free + " free");
    }
}
