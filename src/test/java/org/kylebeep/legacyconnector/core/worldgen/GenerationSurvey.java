package org.kylebeep.legacyconnector.core.worldgen;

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
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/** What the generation code of translated jars keeps between two calls ({@link GenerationState}), one line per entry point: {@code <list: a name, a tab and the path of a translated jar in each line> <out.tsv>}. */
public final class GenerationSurvey {
    private GenerationSurvey() {}

    /** The time this thread has worked, not the time that passed: other programs run beside it. */
    static long cpu() {
        return java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
    }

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

        /** Where the classes of the listed jars are, for the code a mod calls in another one. */
        private final Map<String, List<Path>> places = new HashMap<>();
        private final Map<Path, String> versions = new HashMap<>();
        private final Map<String, Optional<ClassNode>> others = new HashMap<>();
        private final Map<Path, JarFile> open = new HashMap<>();
        private String version = "";

        /** By old game and class: what extends or implements it in any listed jar. */
        private final Map<String, java.util.Set<String>> children = new HashMap<>();

        /** @param kept where the classes of all jars and what each extends are written down, so that the jars are read once */
        void hierarchy(List<String> jars, Path kept) throws IOException {
            if (!Files.exists(kept)) {
                List<String> out = new ArrayList<>();
                for (String line : jars) {
                    Path jar = Path.of(line.split("\t")[1]);
                    String of = version(jar);
                    JarFile f = file(jar);
                    for (var e : java.util.Collections.list(f.entries())) {
                        if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
                        try (InputStream in = f.getInputStream(e)) {
                            ClassReader c = new ClassReader(in);
                            out.add(of + "\t" + c.getClassName() + "\t" + c.getSuperName() + "\t" + String.join(" ", c.getInterfaces()));
                        } catch (RuntimeException broken) {
                            // not a class
                        }
                    }
                    f.close();
                    open.remove(jar);
                }
                Files.write(kept, out, StandardCharsets.UTF_8);
            }
            for (String line : Files.readAllLines(kept, StandardCharsets.UTF_8)) {
                String[] row = line.split("\t", -1);
                children.computeIfAbsent(row[0] + " " + row[2], k -> new java.util.TreeSet<>()).add(row[1]);
                for (String i : row[3].split(" ")) if (!i.isEmpty()) children.computeIfAbsent(row[0] + " " + i, k -> new java.util.TreeSet<>()).add(row[1]);
            }
        }

        @Override
        public java.util.Collection<String> subclasses(String name) {
            java.util.Set<String> out = new java.util.TreeSet<>();
            var todo = new java.util.ArrayDeque<>(children.getOrDefault(version + " " + name, java.util.Set.of()));
            while (!todo.isEmpty()) {
                String c = todo.poll();
                if (out.add(c)) todo.addAll(children.getOrDefault(version + " " + c, java.util.Set.of()));
            }
            return out;
        }

        private final Map<String, FieldUse.Index> uses = new HashMap<>();

        /** What every jar of the list does with other mods' fields, by old game; a jar names no class of its own here, so its own uses do not count. */
        void uses(List<String> jars) throws IOException {
            for (String line : jars) {
                FieldUse code = new FieldUse();
                Path jar = Path.of(line.split("\t")[1]);
                String of = version(jar);
                JarFile f = file(jar);
                for (var e : java.util.Collections.list(f.entries())) {
                    if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
                    try (InputStream in = f.getInputStream(e)) {
                        byte[] bytes = in.readAllBytes();
                        code.read(bytes);
                        if (RANDOMS) randoms(line.split("\t")[0], bytes);
                    } catch (RuntimeException broken) {
                        // not a class
                    }
                }
                f.close();
                open.remove(jar);
                uses.computeIfAbsent(of, k -> new FieldUse.Index()).add(code.others());
                FieldUse.Index alone = new FieldUse.Index();
                alone.add(code.others());
                single.computeIfAbsent(of, k -> new java.util.LinkedHashMap<>()).put(jar, alone);
            }
        }

        private static final boolean RANDOMS = Boolean.getBoolean("randoms");

        /** Says what is put into a field declared as java.util.Random, unless it is a new java.util.Random. */
        private static void randoms(String label, byte[] bytes) {
            ClassNode c = new ClassNode();
            new ClassReader(bytes).accept(c, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            for (var m : c.methods) for (var i : m.instructions) {
                if (!(i instanceof org.objectweb.asm.tree.FieldInsnNode f) || !f.desc.equals("Ljava/util/Random;") || f.getOpcode() != 179 && f.getOpcode() != 181) continue;
                var before = i.getPrevious();
                while (before != null && before.getOpcode() < 0) before = before.getPrevious();
                String from = before == null ? "?" : before instanceof org.objectweb.asm.tree.MethodInsnNode n ? n.owner + "." + n.name + n.desc
                        : before instanceof org.objectweb.asm.tree.FieldInsnNode n ? "field " + n.owner + "." + n.name + " " + n.desc : before instanceof org.objectweb.asm.tree.VarInsnNode n ? "variable " + n.var + " of " + m.desc : "opcode " + before.getOpcode();
                if (!from.startsWith("java/util/Random.<init>")) System.out.println("RANDOM\t" + label + "\t" + f.owner + "." + f.name + "\t" + c.name + "." + m.name + "\t" + from);
            }
        }

        private java.util.Set<String> own = java.util.Set.of();
        /** By old game and jar: what the jar alone does with other mods' fields. */
        private final Map<String, Map<Path, FieldUse.Index>> single = new HashMap<>();
        final Map<Path, Map<String, String>> writes = new HashMap<>();
        final Map<Path, GenerationTable.Alone> followed = new HashMap<>();
        final Map<String, Long> spent = new java.util.TreeMap<>();
        private Path asking;

        private List<String> up(String name) {
            ClassNode c = other(name);
            return c == null ? name.startsWith("legacyconnector/") ? parents(name) : null : parents(name);
        }

        private final Map<String, String> writers = new HashMap<>();
        private Path writersOf;

        @Override
        public String writtenBy(String field, boolean ofItself) {
            if (!asking.equals(writersOf)) writers.clear();
            writersOf = asking;
            String question = (ofItself ? "o " : "w ") + field, known = writers.get(question);
            if (known == null) writers.put(question, known = writer(field, ofItself));
            return known;
        }

        private String writer(String field, boolean ofItself) {
            String bare = GenerationTable.bare(field);
            int dot = bare.lastIndexOf('.');
            if (dot < 0 || ofItself && bare.startsWith("legacyconnector/")) return "";
            String type = bare.substring(0, dot);
            List<Path> declare = places.getOrDefault(type, List.of());
            for (var e : single.getOrDefault(version, Map.of()).entrySet()) {
                Path jar = e.getKey();
                if (jar.equals(asking)) continue;
                if (declare.contains(jar)) {
                    if (own.contains(type)) continue; // another copy of the same mod in the list
                } else {
                    String how = e.getValue().of(bare, this::up);
                    if (bare.equals(field) ? !how.contains("w") : how.isEmpty()) continue;
                }
                Map<String, String> theirs = writes.get(jar);
                if (theirs == null) {
                    var before = own;
                    try {
                        List<ClassNode> classes = classes(jar);
                        own = names(classes);
                        long start = cpu();
                        GenerationTable.Alone all = GenerationTable.alone(classes, this);
                        theirs = all.writes;
                        System.out.println("ALONE " + jar.getParent().getFileName() + "/" + jar.getFileName() + ": " + all.steps + " steps, " + all.generatorSteps + " for the generators, " + (cpu() - start) / 1_000_000 + " ms (asked)");
                        followed.put(jar, all);
                        spent.merge("following the code of jars asked", cpu() - start, Long::sum);
                    } catch (IOException | RuntimeException | StackOverflowError broken) {
                        theirs = Map.of();
                        System.out.println("NOT READ for its writes: " + jar.getFileName() + " " + broken);
                    } finally {
                        own = before;
                    }
                    writes.put(jar, theirs);
                }
                String by = theirs.get(field);
                if (by == null && !ofItself) by = theirs.get("own " + field);
                if (by != null) return by;
            }
            return "";
        }

        static java.util.Set<String> names(List<ClassNode> classes) {
            return classes.stream().map(c -> c.name).collect(java.util.stream.Collectors.toSet());
        }

        static List<ClassNode> classes(Path jar) throws IOException {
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
            return classes;
        }

        @Override
        public ClassNode layer(String name) {
            return load(name);
        }

        @Override
        public boolean foreign(String name) {
            return !own.contains(name) && !name.startsWith("legacyconnector/") && places.getOrDefault(name, List.of()).stream().anyMatch(jar -> version(jar).equals(version));
        }

        @Override
        public String touched(String field) {
            FieldUse.Index index = uses.get(version);
            return index == null ? "" : index.of(field, name -> {
                ClassNode c = other(name);
                if (c == null) return null;
                List<String> out = new ArrayList<>(c.interfaces);
                if (c.superName != null) out.add(c.superName);
                return out;
            });
        }

        void add(Path jar) throws IOException {
            try (JarFile f = new JarFile(jar.toFile())) {
                f.stream().map(java.util.zip.ZipEntry::getName).filter(n -> n.endsWith(".class") && !n.startsWith("META-INF/"))
                        .forEach(n -> places.computeIfAbsent(n.substring(0, n.length() - 6), k -> new ArrayList<>(1)).add(jar));
            }
        }

        /** The jar whose generators are asked about: classes of others are taken from jars of the same old game. */
        void of(Path jar) {
            String now = version(jar);
            if (!now.equals(version)) others.clear();
            version = now;
        }

        /** Which old game's classes the jar's own name. */
        private String version(Path jar) {
            return versions.computeIfAbsent(jar, j -> {
                try {
                    JarFile f = file(j);
                    int looked = 0;
                    for (var e : java.util.Collections.list(f.entries())) {
                        if (!e.getName().endsWith(".class") || looked++ > 200) continue;
                        try (InputStream in = f.getInputStream(e)) {
                            String text = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
                            if (text.contains("legacyconnector/v1_12_2/")) return "1.12.2";
                            if (text.contains("legacyconnector/v1_7_10/")) return "1.7.10";
                        }
                    }
                } catch (IOException e) {
                    // of no known game
                }
                return "";
            });
        }

        private JarFile file(Path jar) throws IOException {
            JarFile f = open.get(jar);
            if (f == null) open.put(jar, f = new JarFile(jar.toFile()));
            return f;
        }

        private ClassNode other(String name) {
            return others.computeIfAbsent(name, n -> {
                for (Path jar : places.getOrDefault(n, List.of())) {
                    if (!version(jar).equals(version)) continue;
                    try (InputStream in = file(jar).getInputStream(file(jar).getEntry(n + ".class"))) {
                        ClassNode c = new ClassNode();
                        new ClassReader(in).accept(c, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                        return Optional.of(c);
                    } catch (IOException | RuntimeException e) {
                        // the next one
                    }
                }
                return Optional.empty();
            }).orElse(null);
        }

        @Override
        public ClassNode get(String name) {
            return GenerationTable.followed(name) ? load(name) : other(name);
        }

        @Override
        public List<String> parents(String name) {
            ClassNode c = load(name);
            if (c == null) c = other(name);
            if (c == null) return null;
            List<String> out = new ArrayList<>(c.interfaces);
            if (c.superName != null) out.add(0, c.superName);
            return out;
        }
    }

    public static void main(String[] args) throws IOException {
        GenerationState.most = Long.getLong("steps", GenerationState.most);
        GenerationState.mostPlaced = Long.getLong("placed", GenerationState.mostPlaced);
        List<String> jars = Files.readAllLines(Path.of(args[0]), StandardCharsets.UTF_8);
        ClassPath code = new ClassPath();
        int entries = 0, free = 0;
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Path.of(args[1]), StandardCharsets.UTF_8))) {
            out.println("jar\tentry\tfree\tshared\town scratch\tstatic scratch\tonce\trunning randoms\treads");
            for (String line : jars) code.add(Path.of(line.split("\t")[1]));
            code.hierarchy(jars, Path.of(args[2]));
            long before = cpu();
            code.uses(jars);
            System.out.println("PART fields every jar uses of others': " + (cpu() - before) / 1_000_000 + " ms for " + jars.size() + " jars");
            for (String line : jars) {
                String[] parts = line.split("\t");
                if (parts.length > 3 && parts[3].equals("other")) continue; // only there for the mods that call it
                String label = parts[0];
                Path jar = Path.of(parts[1]);
                List<ClassNode> classes = ClassPath.classes(jar);
                int here = 0, freeHere = 0;
                long start = cpu();
                code.of(jar);
                code.own = ClassPath.names(classes);
                code.asking = jar;
                List<GenerationState.Verdict> all;
                try {
                    GenerationTable.Alone alone = code.followed.remove(jar);
                    if (alone == null) {
                        alone = GenerationTable.alone(classes, code);
                        System.out.println("ALONE " + label + ": " + alone.steps + " steps, " + alone.generatorSteps + " for the generators, " + (cpu() - start) / 1_000_000 + " ms");
                    }
                    long asks = cpu();
                    code.spent.merge("following its own code", asks - start, Long::sum);
                    GenerationTable.Answers answers = GenerationTable.answers(alone, code);
                    code.spent.merge("asking others, with their code", cpu() - asks, Long::sum);
                    code.writes.put(jar, answers.writes());
                    all = answers.generators();
                } catch (RuntimeException | StackOverflowError broken) {
                    System.out.println("NOT READ: " + label + " " + broken);
                    continue;
                }
                for (GenerationState.Verdict v : all) {
                    here++;
                    if (v.free()) freeHere++;
                    out.println(label + "\t" + v.root() + "\t" + v.free() + "\t" + v.shared() + "\t" + v.own() + "\t" + v.statics() + "\t" + v.once() + "\t" + v.running() + "\t" + v.reads());
                }
                entries += here;
                free += freeHere;
                out.flush();
                if (here > 0) System.out.println(label + ": " + freeHere + " of " + here + " entry points free, " + (cpu() - start) / 1_000_000 + " ms");
            }
        }
        code.spent.forEach((what, nanos) -> System.out.println("PART " + what + ": " + nanos / 1_000_000 + " ms"));
        for (var pool : java.lang.management.ManagementFactory.getMemoryPoolMXBeans()) System.out.println("PEAK " + pool.getName() + ": " + pool.getPeakUsage().getUsed() / 1_000_000 + " MB");
        for (var gc : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) System.out.println("PART " + gc.getName() + ": " + gc.getCollectionCount() + " times, " + gc.getCollectionTime() + " ms");
        System.out.println("GENERATION SURVEY " + jars.size() + " jars, " + entries + " entry points, " + free + " free");
    }
}
