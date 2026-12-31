package org.kylebeep.legacyconnector.core.worldgen;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads the generation code of the old mods ({@link GenerationTable}) while the game runs: one thread of the lowest priority, begun when the server has started,
 * first the mods whose generators have been asked for most. Until a mod's answer is there its generators take turns ({@link GenerationPlan}), so nothing waits
 * for it. What was found is kept by the jar's content and this check's version, with every question that was asked
 * about code outside the jar and its answer; the file counts as long as all of these are answered the same.
 *
 * <p>Asked is the code of the old mods, coremods and libraries. Not asked, and so not known when it writes a field of an old mod: native mods, mods of 1.13.2 to
 * 1.20.1, classes a native mod takes from an old jar, and the classes of content packs.
 */
public final class GenerationReader {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");

    /** The check itself, by its own classes: what other rules answered is not used, and nobody has to count a number up. */
    static String rules() throws java.io.IOException {
        java.security.MessageDigest sha;
        try {
            sha = java.security.MessageDigest.getInstance("SHA-256");
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        List<Class<?>> all = new ArrayList<>();
        for (Class<?> c : List.of(GenerationState.class, GenerationTable.class, GenerationReader.class, FieldUse.class)) all.addAll(List.of(c.getNestMembers()));
        all.sort(java.util.Comparator.comparing(Class::getName));
        for (Class<?> c : all) {
            try (var in = c.getResourceAsStream(c.getName().substring(c.getPackageName().length() + 1) + ".class")) {
                if (in == null) throw new java.io.IOException("no " + c.getName());
                sha.update(in.readAllBytes());
            }
        }
        return java.util.HexFormat.of().formatHex(sha.digest(), 0, 8);
    }

    private GenerationReader() {}

    /** A jar of the pack with classes of an old mod. */
    record Jar(String name, Path path, Map<String, String> parents, Map<String, List<String>> interfaces) {}

    private static boolean begun;
    private static final CountDownLatch STARTED = new CountDownLatch(1);

    /** The server is about to start: what is known from earlier is looked up beside it. */
    public static synchronized void serverStarts() {
        if (begun || LegacyMods.isEmpty() || !LegacyConfig.parallelLegacyGeneration()) return;
        begun = true;
        Thread t = new Thread(GenerationReader::work, "legacyconnector-generation-reader");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    /** The server has started: code that is not known yet is read. */
    public static void serverStarted() {
        STARTED.countDown();
    }

    private static void work() {
        try {
            Path folder = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve(".legacyconnector/generation");
            String game = rules() + " " + net.minecraft.SharedConstants.getCurrentVersion().getName() + " " + net.neoforged.fml.ModList.get().getModContainerById("neoforge").map(m -> m.getModInfo().getVersion().toString()).orElse("");
            Set set = new Set(jars(), GenerationReader.class.getClassLoader(), game);
            if (set.unreadable() != null) {
                LOG.warn("{} cannot be read, and nobody knows what its code does with other mods' fields: every old generator takes turns", set.unreadable());
                return;
            }
            // before the first table is handed out: a call that takes the turns of all mods finds those too whose code has not run yet
            for (Jar jar : set.jars) lock(jar.parents.keySet(), GenerationReader.class);
            List<Jar> left = new ArrayList<>();
            for (Jar jar : set.jars) if (!known(set, jar, folder)) left.add(jar);
            STARTED.await();
            while (!left.isEmpty()) {
                Jar next = left.get(0);
                long most = -1;
                for (Jar jar : left) {
                    long asked = GenerationPlan.asked(jar.parents.keySet());
                    if (asked > most) {
                        most = asked;
                        next = jar;
                    }
                }
                left.remove(next);
                read(set, next, folder);
            }
        } catch (InterruptedException e) {
            // the game ends
        } catch (Throwable e) { // the mods take turns, as without it
            LOG.warn("Reading the generation code of old mods ended early, the mods left take turns: {}", e.toString());
        }
    }

    /** Makes the lock of the mod that has the classes. */
    static void lock(Collection<String> classes, Class<?> near) {
        for (String name : classes) if (org.kylebeep.legacyconnector.core.LegacyModLocks.ofNamed(name, near) != null) return;
    }

    private static List<Jar> jars() {
        List<Jar> out = new ArrayList<>();
        java.util.Set<Object> seen = new java.util.HashSet<>();
        java.util.Set<Path> paths = new java.util.HashSet<>();
        java.util.Set<String> classes = new java.util.HashSet<>();
        for (LegacyModRecord mod : LegacyMods.all()) {
            if (mod.container == null) continue;
            var file = mod.container.getModInfo().getOwningFile().getFile();
            if (!seen.add(file)) continue;
            Path path = file.getFilePath();
            paths.add(path.toAbsolutePath().normalize());
            if (path.getFileSystem() != java.nio.file.FileSystems.getDefault() || !Files.isRegularFile(path)) {
                out.add(new Jar(file.getFileName(), path, Map.of(), Map.of())); // not to be read
                continue;
            }
            Map<String, String> parents = new LinkedHashMap<>();
            Map<String, List<String>> interfaces = new HashMap<>();
            for (var c : file.getScanResult().getClasses()) {
                String name = c.clazz().getInternalName();
                parents.put(name, c.parent() == null ? "java/lang/Object" : c.parent().getInternalName());
                interfaces.put(name, c.interfaces().stream().map(org.objectweb.asm.Type::getInternalName).toList());
            }
            out.add(new Jar(file.getFileName(), path, parents, interfaces));
            classes.addAll(parents.keySet());
        }
        // the ones without a mod: coremods, libraries, classes that several mods brought and the loader keeps once
        for (String line : org.kylebeep.legacyconnector.core.flags.Flags.OLD_JARS.get("").split("\n")) {
            if (line.isBlank() || !paths.add(Path.of(line).normalize())) continue;
            Jar jar = plain(Path.of(line));
            if (jar != null && (jar.parents.isEmpty() || !classes.containsAll(jar.parents.keySet()))) out.add(jar); // else the same file by another path
        }
        return out;
    }

    /** A jar the game knows no mod of; null when it is one of a newer mod, whose code runs as the game's own. */
    static Jar plain(Path path) {
        Map<String, String> parents = new LinkedHashMap<>();
        Map<String, List<String>> interfaces = new HashMap<>();
        try (java.util.jar.JarFile jar = new java.util.jar.JarFile(path.toFile(), false)) {
            var manifest = jar.getManifest();
            if (manifest != null && "1.20.1".equals(manifest.getMainAttributes().getValue("LegacyConnector-Legacy-Version"))) return null;
            for (ZipEntry e : java.util.Collections.list(jar.entries())) {
                if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/") || e.getName().endsWith("module-info.class")) continue;
                try (InputStream in = jar.getInputStream(e)) {
                    ClassReader c = new ClassReader(in);
                    if (!e.getName().equals(c.getClassName() + ".class")) continue;
                    parents.put(c.getClassName(), c.getSuperName() == null ? "java/lang/Object" : c.getSuperName());
                    interfaces.put(c.getClassName(), List.of(c.getInterfaces()));
                } catch (RuntimeException broken) {
                    // no class the game could load either
                }
            }
            return new Jar(path.getFileName().toString(), path, parents, interfaces);
        } catch (IOException e) {
            LOG.warn("The old jar {} cannot be read: {}", path.getFileName(), e.toString());
            return new Jar(path.getFileName().toString(), path, Map.of(), Map.of());
        }
    }

    /** The old mods of the pack, and what may be asked of the code outside one of them. */
    static final class Set {
        final List<Jar> jars;
        final String game;
        private final ClassLoader layer;
        private final Map<String, Jar> places = new HashMap<>();
        private final Map<String, java.util.Set<String>> children = new HashMap<>();
        private final Map<Jar, String> contents = new HashMap<>();

        Set(List<Jar> jars, ClassLoader layer, String game) {
            this.jars = jars;
            this.layer = layer;
            this.game = game;
            for (Jar jar : jars) {
                jar.parents.forEach((name, up) -> {
                    if (places.putIfAbsent(name, jar) != null) return;
                    children.computeIfAbsent(up, k -> new TreeSet<>()).add(name);
                    for (String i : jar.interfaces.get(name)) children.computeIfAbsent(i, k -> new TreeSet<>()).add(name);
                });
            }
        }

        /** Names the classes of the jar by what they are: another build of a mod is another jar, the same one in another place is not. */
        String content(Jar jar) {
            return contents.computeIfAbsent(jar, j -> {
                var all = new TreeMap<String, Long>();
                try (ZipFile zip = new ZipFile(j.path.toFile())) {
                    for (ZipEntry e : java.util.Collections.list(zip.entries())) if (e.getName().endsWith(".class")) all.put(e.getName(), e.getCrc());
                    var sha = java.security.MessageDigest.getInstance("SHA-256");
                    all.forEach((name, crc) -> sha.update((name + ' ' + crc + '\n').getBytes(StandardCharsets.UTF_8)));
                    return java.util.HexFormat.of().formatHex(sha.digest(), 0, 16);
                } catch (IOException | java.security.NoSuchAlgorithmException e) {
                    return "unreadable";
                }
            });
        }

        /** The name of a jar that cannot be read, or null. */
        String unreadable() {
            for (Jar jar : jars) if (content(jar).equals("unreadable")) return jar.name;
            return null;
        }

        private final Map<Jar, Map<String, String>> uses = new HashMap<>();
        private final Map<Jar, FieldUse.Index> others = new HashMap<>();
        /** Where the uses of each jar are kept, by its content. */
        private Path folder;

        /** What every other jar of the set does with a field of this one. When one of them cannot be read nobody knows, and the generators take turns. */
        String touched(String field) {
            if (field.lastIndexOf('.') < 0) return "";
            Jar at = places.get(field.substring(0, field.lastIndexOf('.')));
            return others.computeIfAbsent(at, a -> {
                FieldUse.Index index = new FieldUse.Index();
                for (Jar jar : jars) if (jar != a) index.add(uses(jar));
                return index;
            }).of(field, name -> places.containsKey(name) ? parents(name) : null);
        }

        /** What generators and placed blocks write, by jar ({@link GenerationTable.Answers#writes}). */
        private final Map<Jar, Map<String, String>> writes = new HashMap<>();
        private final Map<Jar, FieldUse.Index> single = new HashMap<>();
        /** Jars whose code was followed because another one asked, with what that asked: their own turn need not do it again. */
        private final Map<Jar, GenerationTable.Alone> followed = new HashMap<>();
        private final Map<Jar, java.util.Set<String>> askedFor = new HashMap<>();
        /** Whether code may be read to answer: not while the kept answers are only looked through. */
        private boolean reading;

        /** The generator or placed block of another jar than {@code of} that writes the field, or nothing. Only jars that have a hand on the field at all are read. */
        String writtenBy(Jar of, String field, boolean own) {
            return writer(of, field, own, false);
        }

        /** @param place whether one of the writing jar's classes is asked for and not the method */
        private String writer(Jar of, String field, boolean own, boolean place) {
            String bare = GenerationTable.bare(field);
            int dot = bare.lastIndexOf('.');
            if (dot < 0 || own && bare.startsWith("legacyconnector/")) return "";
            Jar declares = places.get(bare.substring(0, dot));
            for (Jar jar : jars) {
                if (jar == of) continue;
                if (jar != declares) {
                    String how = does(jar, bare);
                    if (bare.equals(field) ? !how.contains("w") : how.isEmpty()) continue;
                }
                Map<String, String> theirs = writes(jar);
                String by = theirs.get(field);
                if (by == null && !own) by = theirs.get("own " + field);
                if (by != null) return place ? jar.parents.keySet().iterator().next() : by;
            }
            return "";
        }

        /** What one jar does with a field. */
        private String does(Jar jar, String field) {
            return single.computeIfAbsent(jar, j -> {
                FieldUse.Index index = new FieldUse.Index();
                index.add(uses(j));
                return index;
            }).of(field, name -> places.containsKey(name) || name.startsWith("legacyconnector/") ? parents(name) : null);
        }

        /** The jars that do something with a field of {@code of}, by their first class. */
        List<String> touching(Jar of, String field) {
            List<String> out = new ArrayList<>();
            for (Jar jar : jars) if (jar != of && !does(jar, field).isEmpty()) out.add(jar.parents.keySet().iterator().next());
            return out;
        }

        private Map<String, String> writes(Jar jar) {
            Map<String, String> known = writes.get(jar);
            if (known != null) return known;
            List<String> lines = kept(this, jar, folder, false);
            Map<String, String> out = new HashMap<>();
            if (lines != null) {
                for (String line : lines) if (line.startsWith("w\t")) out.put(line.split("\t", -1)[1], line.split("\t", -1)[2]);
            } else {
                if (!reading) throw new IllegalStateException("the code of " + jar.name + " has to be read first");
                try (Asked code = new Asked(this, jar)) {
                    GenerationTable.Alone all = GenerationTable.alone(code.all(), code);
                    out.putAll(all.writes);
                    followed.put(jar, all);
                    askedFor.put(jar, code.questions);
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException("what the generators of " + jar.name + " write is not known", e);
                }
            }
            writes.put(jar, out);
            return out;
        }

        private Map<String, String> uses(Jar jar) {
            Map<String, String> known = uses.get(jar);
            if (known != null) return known;
            Path kept = folder == null ? null : folder.resolve(content(jar) + ".uses");
            Map<String, String> out = new TreeMap<>();
            try {
                List<String> lines = kept != null && Files.isRegularFile(kept) ? Files.readAllLines(kept, StandardCharsets.UTF_8) : List.of();
                if (lines.size() > 1 && lines.get(0).equals(game) && lines.get(lines.size() - 1).equals("end")) {
                    for (String line : lines.subList(1, lines.size() - 1)) out.put(line.substring(0, line.indexOf('\t')), line.substring(line.indexOf('\t') + 1));
                } else {
                    FieldUse code = new FieldUse();
                    try (ZipFile zip = new ZipFile(jar.path.toFile())) {
                        for (ZipEntry e : java.util.Collections.list(zip.entries())) {
                            if (!e.getName().endsWith(".class") || !jar.parents.containsKey(e.getName().substring(0, e.getName().length() - 6))) continue;
                            try (InputStream in = zip.getInputStream(e)) {
                                code.read(in.readAllBytes());
                            }
                        }
                    }
                    out.putAll(code.others());
                    if (kept != null) keep(folder, kept, out, game);
                }
            } catch (IOException e) {
                throw new java.io.UncheckedIOException("what " + jar.name + " does with other mods' fields is not known", e);
            }
            uses.put(jar, out);
            return out;
        }

        private static void keep(Path folder, Path kept, Map<String, String> uses, String game) {
            List<String> lines = new ArrayList<>(List.of(game));
            uses.forEach((field, how) -> lines.add(field + "\t" + how));
            lines.add("end");
            write(folder, kept, lines);
        }

        /** A class file of the layer or of the game. */
        private byte[] outside(String name) {
            try (InputStream in = layer.getResourceAsStream(name + ".class")) {
                return in == null ? null : in.readAllBytes();
            } catch (IOException e) {
                return null;
            }
        }

        /** The answer to a question about code outside a jar, as it is written down. */
        String answer(Jar of, String question) {
            String name = question.substring(2);
            switch (question.charAt(0)) {
                case 'c': {
                    Jar at = places.get(name);
                    if (at != null) return content(at);
                    byte[] bytes = GenerationTable.followed(name) ? outside(name) : null;
                    if (bytes == null) return "-";
                    CRC32 crc = new CRC32();
                    crc.update(bytes);
                    return Long.toHexString(crc.getValue());
                }
                case 'p': {
                    List<String> up = parents(name);
                    return up == null ? "-" : String.join(" ", up);
                }
                case 'l': {
                    byte[] bytes = outside(name);
                    if (bytes == null) return "-";
                    CRC32 crc = new CRC32();
                    crc.update(bytes);
                    return Long.toHexString(crc.getValue());
                }
                case 'w':
                    return writtenBy(of, name, false);
                case 'o':
                    return writtenBy(of, name, true);
                case 't':
                    return String.join(" ", touching(of, name));
                case 'f':
                    return touched(name);
                default:
                    return String.join(" ", below(name));
            }
        }

        List<String> parents(String name) {
            Jar at = places.get(name);
            List<String> out = new ArrayList<>();
            if (at != null) {
                out.add(at.parents.get(name));
                out.addAll(at.interfaces.get(name));
                return out;
            }
            byte[] bytes = outside(name);
            if (bytes == null) return null;
            ClassReader c = new ClassReader(bytes);
            if (c.getSuperName() != null) out.add(c.getSuperName());
            out.addAll(List.of(c.getInterfaces()));
            return out;
        }

        java.util.Set<String> below(String name) {
            java.util.Set<String> out = new TreeSet<>();
            var todo = new java.util.ArrayDeque<>(children.getOrDefault(name, java.util.Set.of()));
            while (!todo.isEmpty()) {
                String c = todo.poll();
                if (out.add(c)) todo.addAll(children.getOrDefault(c, java.util.Set.of()));
            }
            return out;
        }
    }

    /** What one jar's code asks, written down as it asks. */
    private static final class Asked implements GenerationState.Code, AutoCloseable {
        final Set set;
        final Jar of;
        final java.util.Set<String> questions = new TreeSet<>();
        private final Map<String, java.util.Optional<ClassNode>> read = new HashMap<>();
        private final Map<String, java.util.Optional<List<String>>> up = new HashMap<>();
        private final Map<Jar, ZipFile> open = new HashMap<>();
        private final Map<String, ClassNode> layers = new HashMap<>();
        private final Map<String, String> writers = new HashMap<>();

        Asked(Set set, Jar of) {
            this.set = set;
            this.of = of;
        }

        List<ClassNode> all() throws IOException {
            List<ClassNode> out = new ArrayList<>();
            ZipFile zip = zip(of);
            for (ZipEntry e : java.util.Collections.list(zip.entries())) {
                if (!e.getName().endsWith(".class") || !of.parents.containsKey(e.getName().substring(0, e.getName().length() - 6))) continue;
                try (InputStream in = zip.getInputStream(e)) {
                    out.add(node(in.readAllBytes()));
                }
            }
            return out;
        }

        private ZipFile zip(Jar jar) throws IOException {
            ZipFile z = open.get(jar);
            if (z == null) open.put(jar, z = new ZipFile(jar.path.toFile()));
            return z;
        }

        @Override
        public ClassNode get(String name) {
            return read.computeIfAbsent(name, n -> {
                Jar at = set.places.get(n);
                if (at == null && !n.startsWith("java/")) questions.add("c " + n);
                if (at == null) return GenerationTable.followed(n) ? java.util.Optional.ofNullable(set.outside(n)).map(Asked::node) : java.util.Optional.empty();
                if (at != of) questions.add("c " + n);
                try {
                    ZipEntry e = zip(at).getEntry(n + ".class");
                    if (e == null) return java.util.Optional.empty();
                    try (InputStream in = zip(at).getInputStream(e)) {
                        return java.util.Optional.of(node(in.readAllBytes()));
                    }
                } catch (IOException e) {
                    return java.util.Optional.empty();
                }
            }).orElse(null);
        }

        @Override
        public List<String> parents(String name) {
            return up.computeIfAbsent(name, n -> {
                Jar at = set.places.get(n);
                if (n.startsWith("legacyconnector/") || at != null && at != of) questions.add("p " + n);
                return java.util.Optional.ofNullable(set.parents(n));
            }).orElse(null);
        }

        @Override
        public Collection<String> subclasses(String name) {
            questions.add("s " + name);
            return set.below(name);
        }

        @Override
        public String touched(String field) {
            if (field.lastIndexOf('.') < 0 || set.places.get(field.substring(0, field.lastIndexOf('.'))) != of) return "";
            questions.add("f " + field);
            return set.touched(field);
        }

        @Override
        public ClassNode layer(String name) {
            if (set.places.containsKey(name)) return null;
            questions.add("l " + name);
            byte[] bytes = set.outside(name);
            return bytes == null ? null : layers.computeIfAbsent(name, n -> node(bytes));
        }

        @Override
        public String writtenBy(String field, boolean own) {
            String question = (own ? "o " : "w ") + field;
            questions.add(question);
            return writers.computeIfAbsent(question, q -> set.writtenBy(of, field, own)); // many generators of a mod read the same
        }

        @Override
        public Collection<String> writing(String field, boolean own) {
            String type = set.writer(of, field, own, true); // the question who writes it has been asked
            return type.isEmpty() ? List.of() : List.of(type);
        }

        @Override
        public Collection<String> touching(String field) {
            questions.add("t " + field);
            return set.touching(of, field);
        }

        @Override
        public boolean foreign(String name) {
            Jar at = set.places.get(name);
            return at != null && at != of;
        }

        private static ClassNode node(byte[] bytes) {
            ClassNode c = new ClassNode();
            new ClassReader(bytes).accept(c, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return c;
        }

        @Override
        public void close() throws IOException {
            for (ZipFile z : open.values()) z.close();
        }
    }

    private static Path file(Set set, Jar jar, Path folder) {
        return folder.resolve(set.content(jar) + ".tsv");
    }

    /** Whether an earlier answer for the jar still counts; it is given to the generators then. */
    static boolean known(Set set, Jar jar, Path folder) {
        set.folder = folder;
        set.reading = false;
        List<String> lines = kept(set, jar, folder, true);
        if (lines == null) return false;
        give(lines);
        return true;
    }

    /**
     * What is kept of a jar, or null when it does not count any more. {@code all}: also what was asked about the writes of other mods' generators; what the
     * jar's own write does not rest on that.
     */
    private static List<String> kept(Set set, Jar jar, Path folder, boolean all) {
        Path file = folder == null ? null : file(set, jar, folder);
        if (file == null || !Files.isRegularFile(file)) return null;
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            if (lines.isEmpty() || !lines.get(0).equals(set.game) || !lines.get(lines.size() - 1).equals("end")) return null;
            for (String line : lines) {
                if (!line.startsWith("?\t") || !all && (line.startsWith("?\tw ") || line.startsWith("?\to "))) continue;
                String[] row = line.split("\t", -1);
                if (!set.answer(jar, row[1]).equals(row[2])) return null;
            }
            return lines;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Reads a jar's code, keeps what was found and gives it to the generators. */
    static void read(Set set, Jar jar, Path folder) {
        set.folder = folder;
        set.reading = true;
        long start = System.nanoTime();
        List<String> lines = new ArrayList<>(List.of(set.game));
        int free = 0, all = 0;
        try (Asked code = new Asked(set, jar)) {
            GenerationTable.Alone alone = set.followed.remove(jar);
            if (alone == null) alone = GenerationTable.alone(code.all(), code);
            else code.questions.addAll(set.askedFor.remove(jar));
            GenerationTable.Answers answers = GenerationTable.answers(alone, code);
            String table = GenerationTable.text(answers);
            if (table != null) for (String row : table.split("\n")) lines.add("g\t" + row);
            for (String c : answers.judged()) {
                List<String> why = new ArrayList<>();
                answers.placed().forEach((at, what) -> {
                    if (at.substring(0, at.lastIndexOf('.')).equals(c)) why.add(at.substring(at.lastIndexOf('.') + 1) + ": " + what);
                });
                lines.add("p\t" + c + "\t" + (why.isEmpty() ? "free" : "turn") + "\t" + String.join("; ", why).replace('\t', ' ').replace('\n', ' '));
            }
            answers.writes().forEach((field, by) -> lines.add("w\t" + field + "\t" + by));
            set.writes.put(jar, answers.writes());
            for (String q : code.questions) lines.add("?\t" + q + "\t" + set.answer(jar, q));
            for (var v : answers.generators()) {
                all++;
                if (v.free()) free++;
            }
        } catch (IOException | RuntimeException | StackOverflowError | OutOfMemoryError e) {
            LOG.warn("The generation code of {} could not be read, its generators take turns: {}", jar.name, e.toString());
            return;
        }
        lines.add("end");
        write(folder, file(set, jar, folder), lines);
        give(lines);
        if (all > 0) LOG.info("Read the generation code of {} in {} ms: {} of {} generators share nothing between chunks", jar.name, (System.nanoTime() - start) / 1_000_000, free, all);
    }

    private static void write(Path folder, Path file, List<String> lines) {
        try {
            Files.createDirectories(folder);
            Path part = Files.createTempFile(folder, "part", ".tmp");
            Files.write(part, lines, StandardCharsets.UTF_8);
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.warn("What is known of old mods' generation code could not be kept in {}: {}", file.getFileName(), e.toString());
        }
    }

    /** The blocks first: a generator that runs beside others may place them. */
    private static void give(List<String> lines) {
        for (String line : lines) if (line.startsWith("p\t")) {
            String[] row = line.split("\t", -1);
            PlacedCode.judged(row[1].replace('/', '.'), row[2].equals("free"));
        }
        for (String line : lines) if (line.startsWith("g\t")) GenerationPlan.know(line.substring(2).split("\t", -1));
    }
}
