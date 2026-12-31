package org.kylebeep.legacyconnector.loader.transform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Which mods of other legacy versions each version's mods can work with. A mod's integration with another mod is written against that mod's
 * API; when the other mod is installed for another Minecraft version, the integration works if the API it calls is the same there (same classes,
 * members of the same names and arity; the game types in between are converted at run time, see {@code CrossVersionCalls}), and crashes if the
 * API was rewritten between the versions (an integration written for a library's 1.12.2 rewrite, given the library's 1.7.10 release). Every reference the jars of one version make to classes only
 * another version's jars hold is checked against those classes, and a class of the other mod's own package that no jar holds is missing too; a mod none of whose referenced members is missing counts as loaded for the
 * other version ({@code isModLoaded}, {@code @Optional}), the others stay absent for it, as before.
 * <p>
 * Also the owner index the call rewriting uses: for each class only one family's jars hold, that family. Results are cached per jar set.
 */
public final class CrossVersionFit {
    /** Bump when the result format or the rules change. */
    private static final String FORMAT = "cross-version-fit 10";

    /**
     * @param fit    {@code family:modId} pairs: the mod (of another family) counts as loaded for that family's mods
     * @param owners class (internal name) to the family whose jars alone hold it
     * @param notes  why some mods stay absent for a family (one example reference each)
     */
    /**
     * @param implemented the other versions' classes (as their jars name them) that some mod here extends or implements, with their parents
     * @param classes     the declarations of the classes one family alone holds
     * @param fills       per family, the API its add-ons get filled ({@link CrossFillTable})
     */
    public record Result(Set<String> fit, Map<String, LegacyVersion> owners, List<String> notes, Set<String> implemented, Classes classes,
            Map<LegacyVersion, CrossFillTable> fills) {
        public static final Result NONE = new Result(Set.of(), Map.of(), List.of(), Set.of(), new Classes(Map.of()), Map.of());

        /** The same, as the running translation asks it: which classes' families and which implemented classes it looked at ({@link TranslationDeps}). */
        Result recorded() {
            if (!TranslationDeps.active()) return this;
            Map<String, LegacyVersion> asked = new java.util.AbstractMap<>() {
                private LegacyVersion ask(Object key) {
                    LegacyVersion v = owners.get(key);
                    if (key instanceof String name) TranslationDeps.record(SetAnswersHosted.CROSS_OWNER, name, () -> v == null ? "-" : v.id());
                    return v;
                }

                @Override
                public LegacyVersion get(Object key) {
                    return ask(key);
                }

                @Override
                public boolean containsKey(Object key) {
                    return ask(key) != null;
                }

                @Override
                public boolean isEmpty() {
                    TranslationDeps.record(SetAnswersHosted.CROSS_ANY, "", () -> String.valueOf(!owners.isEmpty()));
                    return owners.isEmpty();
                }

                @Override
                public Set<Entry<String, LegacyVersion>> entrySet() {
                    TranslationDeps.readWhole("classes of other versions iterated");
                    return owners.entrySet();
                }
            };
            return new Result(fit, asked, notes, TranslationDeps.asked(SetAnswersHosted.CROSS_IMPLEMENTED, implemented), classes, fills);
        }

        /** The answers to what {@link #recorded} asks; null for another kind. */
        String answer(String kind, String question) {
            return switch (kind) {
                case SetAnswersHosted.CROSS_OWNER -> owners.get(question) == null ? "-" : owners.get(question).id();
                case SetAnswersHosted.CROSS_ANY -> String.valueOf(!owners.isEmpty());
                case SetAnswersHosted.CROSS_IMPLEMENTED -> String.valueOf(implemented.contains(question));
                case SetAnswersHosted.CROSS_CLASS -> classes.stamp(question);
                default -> null;
            };
        }

        /** The filled APIs of every family: they change what classes are named, so they are part of every key. */
        public String fillsKey() {
            StringBuilder out = new StringBuilder();
            for (var e : new java.util.TreeMap<>(fills).entrySet()) out.append('|').append(e.getKey()).append('=').append(e.getValue().fingerprint());
            return out.toString();
        }

        /**
         * {@code <family>:<lower-case id>} of the other-version mods a family's code links to whose API differs there (the notes' "mods do not
         * see" lines): a mod the family's code never links to is in neither this nor {@link #fit}.
         */
        public Set<String> unfit() {
            Set<String> out = new java.util.TreeSet<>();
            String see = " mods do not see ";
            for (String n : notes) {
                int i = n.indexOf(see), p = i < 0 ? -1 : n.indexOf(" (", i + see.length());
                if (i > 0 && p > 0 && n.indexOf("): its API differs", p) > 0) out.add(n.substring(0, i) + ":" + n.substring(i + see.length(), p).toLowerCase(Locale.ROOT));
            }
            return out;
        }

        /** What the rewritten calls of a translated jar depend on (part of its cache key). */
        public String fingerprint() {
            StringBuilder out = new StringBuilder().append(new java.util.TreeSet<>(fit)).append('|').append(new java.util.TreeSet<>(implemented)).append('|')
                    .append(ownersKey(owners));
            for (var e : new java.util.TreeMap<>(fills).entrySet()) out.append('|').append(e.getKey()).append('=').append(e.getValue().fingerprint());
            return out.toString();
        }
    }

    /**
     * The owners map as part of a cache key: the same text in every launch. Not the map's {@code hashCode()}: its values are enum constants,
     * whose hash is another one in each JVM, so every launch of a pack with mods of two versions translated all its jars again.
     */
    static String ownersKey(Map<String, LegacyVersion> owners) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            new java.util.TreeMap<>(owners).forEach((c, v) -> md.update((c + "=" + v.id() + ";").getBytes(StandardCharsets.UTF_8)));
            return java.util.HexFormat.of().formatHex(md.digest()).substring(0, 16);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The declarations (no code) of the classes one family's jars alone hold, read from their jars when asked for. */
    public static final class Classes {
        private final Map<String, LegacyJar> jarOf;
        private final Map<String, java.util.Optional<ClassNode>> read = new java.util.concurrent.ConcurrentHashMap<>();

        Classes(Map<String, LegacyJar> jarOf) {
            this.jarOf = jarOf;
        }

        /** For tests: classes already read. */
        static Classes of(Map<String, ClassNode> nodes) {
            Map<String, LegacyJar> jars = new java.util.HashMap<>();
            for (String n : nodes.keySet()) jars.put(n, null);
            Classes c = new Classes(jars);
            nodes.forEach((n, node) -> c.read.put(n, java.util.Optional.of(node)));
            return c;
        }

        /** The jar that holds the class, or null. */
        public LegacyJar jarOf(String name) {
            return name == null ? null : jarOf.get(name);
        }

        private final Map<String, String> stamps = new java.util.concurrent.ConcurrentHashMap<>();

        /** The content of the class file {@link #get} reads. */
        String stamp(String name) {
            if (!jarOf.containsKey(name)) return "-";
            return stamps.computeIfAbsent(name, n -> {
                LegacyJar jar = jarOf.get(n);
                if (jar == null) return "read"; // a test's own class
                try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
                    ZipEntry e = zip.getEntry(n + ".class");
                    if (e == null) return "none";
                    try (InputStream in = zip.getInputStream(e)) {
                        return TranslationDeps.digest(in.readAllBytes());
                    }
                } catch (IOException | RuntimeException ex) {
                    return "unread " + ex;
                }
            });
        }

        /** The class as its jar holds it (game types as {@code net/minecraft/...}), or null. */
        public ClassNode get(String name) {
            if (name == null) return null;
            TranslationDeps.record(SetAnswersHosted.CROSS_CLASS, name, () -> stamp(name));
            if (!jarOf.containsKey(name)) return null;
            return read.computeIfAbsent(name, n -> {
                try (ZipFile zip = new ZipFile(jarOf.get(n).existing().toFile())) {
                    ZipEntry e = zip.getEntry(n + ".class");
                    if (e == null) return java.util.Optional.empty();
                    ClassNode node = new ClassNode();
                    try (InputStream in = zip.getInputStream(e)) {
                        new ClassReader(in.readAllBytes()).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    }
                    return java.util.Optional.of(node);
                } catch (IOException | RuntimeException ex) {
                    return java.util.Optional.empty();
                }
            }).orElse(null);
        }

        /** The class and the mod classes it extends or implements, nearest first. */
        public List<ClassNode> withParents(String name) {
            List<ClassNode> out = new ArrayList<>();
            List<String> todo = new ArrayList<>();
            todo.add(name);
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < todo.size(); i++) {
                if (todo.get(i) == null || !seen.add(todo.get(i))) continue;
                ClassNode n = get(todo.get(i));
                if (n == null) continue;
                out.add(n);
                todo.add(n.superName);
                todo.addAll(n.interfaces);
            }
            return out;
        }
    }

    private static Map<LegacyVersion, CrossFillTable> fills(Set<LegacyVersion> families, Map<String, LegacyVersion> owners, java.util.function.Supplier<InputStream> table) {
        Map<LegacyVersion, CrossFillTable> out = new EnumMap<>(LegacyVersion.class);
        for (LegacyVersion f : families) {
            try (InputStream in = table == null ? null : table.get()) {
                CrossFillTable t = CrossFillTable.forFamily(f, owners, in);
                if (!t.isEmpty()) out.put(f, t);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }
        return out;
    }

    private CrossVersionFit() {}

    /**
     * {@code -Dlegacyconnector.crossFitEveryGap=true}: every reference that keeps a mod from counting as loaded for another version's mods goes
     * to the log (the report names only the first), for writing the fills of {@code cross-fills.tsv} in one pass; the cached result is ignored.
     */
    private static final boolean EVERY_GAP = org.kylebeep.legacyconnector.loader.LoaderFlags.CROSS_FIT_EVERY_GAP.on();
    private static final List<String> GAPS = new ArrayList<>();

    private static void gap(Map<String, String> bad, LegacyModDecl mod, String problem) {
        bad.putIfAbsent(mod.legacyId.toLowerCase(Locale.ROOT), problem);
        if (EVERY_GAP) GAPS.add(mod.legacyId + ": " + problem);
    }

    public static Result compute(List<LegacyJar> jars, Path cacheDir) {
        return compute(jars, cacheDir, null);
    }

    /** @param table opens the runtime's {@code cross-fills.tsv} ({@link CrossFillTable}); null, or giving null, for none */
    public static Result compute(List<LegacyJar> jars, Path cacheDir, java.util.function.Supplier<InputStream> table) {
        return compute(jars, cacheDir, table, null);
    }

    /** @param ahead tells which methods the translation will remove, whose code asks nothing of another mod; null: all code counts */
    public static Result compute(List<LegacyJar> jars, Path cacheDir, java.util.function.Supplier<InputStream> table, StrippedAhead ahead) {
        Map<LegacyVersion, List<LegacyJar>> byFamily = new EnumMap<>(LegacyVersion.class);
        for (LegacyJar j : jars) if (j.version != null) byFamily.computeIfAbsent(j.version.family(), f -> new ArrayList<>()).add(j);
        if (byFamily.size() < 2) return Result.NONE;

        // class -> family, and class -> jar; a class two families hold is in a shared package (CrossVersionPackages gives each its own copy)
        Map<String, LegacyVersion> owners = new HashMap<>();
        Map<String, LegacyJar> jarOf = new HashMap<>();
        Set<String> shared = new HashSet<>();
        Map<LegacyJar, List<String>> namesOf = new java.util.IdentityHashMap<>();
        for (var e : byFamily.entrySet()) {
            for (LegacyJar j : e.getValue()) {
                List<String> names = classNames(j);
                namesOf.put(j, names);
                for (String c : names) {
                    LegacyVersion had = owners.putIfAbsent(c, e.getKey());
                    if (had == null) jarOf.put(c, j);
                    else if (had != e.getKey()) shared.add(c);
                }
            }
        }
        Set<String> all = new HashSet<>(owners.keySet());
        for (String c : shared) {
            owners.remove(c);
            jarOf.remove(c);
        }

        Map<LegacyVersion, CrossFillTable> fills = fills(byFamily.keySet(), owners, table);
        Classes classes = new Classes(jarOf);
        Set<String> implemented = new TreeSet<>();
        String key = key(byFamily, fills);
        Path cache = cacheDir == null ? null : cacheDir.resolve("cross-version-fit.txt");
        Result cached = EVERY_GAP ? null : read(cache, key, owners, classes, fills, jars, ahead);
        if (cached != null) return cached;
        GAPS.clear();

        // per family: the other families' mod ids, and the ones some reference does not link to
        Map<LegacyVersion, Map<String, String>> unfit = new EnumMap<>(LegacyVersion.class);
        // mods a family's jars link to directly; only those can count as loaded (nothing linked = nothing checked)
        Map<LegacyVersion, Set<String>> linked = new EnumMap<>(LegacyVersion.class);
        Map<String, ClassShape> shapes = new HashMap<>();
        Map<LegacyVersion, List<LegacyJar>> byFamilyView = byFamily;
        Map<LegacyJar, ZipFile> open = new HashMap<>();
        // a bar in the early loading window: this reads every legacy class once, which takes a while for a big pack (cached afterwards)
        int total = 0;
        for (List<LegacyJar> l : byFamilyView.values()) total += l.size();
        Bar bar = new Bar(total);
        try {
            for (var e : byFamilyView.entrySet()) {
                LegacyVersion family = e.getKey();
                Map<String, String> bad = unfit.computeIfAbsent(family, f -> new LinkedHashMap<>());
                Set<String> used = linked.computeIfAbsent(family, f -> new HashSet<>());
                ModPackages packages = modPackages(byFamilyView, family, owners, namesOf);
                for (LegacyJar j : e.getValue()) {
                    bar.next(j.fileName());
                    scanJar(j, family, owners, jarOf, shapes, open, bad, used, classes, fills.getOrDefault(family, CrossFillTable.NONE), implemented, packages, all, ahead);
                }
            }
        } finally {
            bar.close();
            for (ZipFile z : open.values()) {
                try {
                    z.close();
                } catch (IOException ignored) {
                    // read only
                }
            }
        }

        Set<String> fit = new TreeSet<>();
        List<String> notes = new ArrayList<>();
        for (LegacyVersion family : byFamily.keySet()) {
            Set<String> own = new HashSet<>();
            for (LegacyJar j : byFamily.get(family)) for (LegacyModDecl m : j.mods) own.add(m.legacyId.toLowerCase(Locale.ROOT));
            for (var other : byFamily.entrySet()) {
                if (other.getKey() == family) continue;
                for (LegacyJar j : other.getValue()) {
                    for (LegacyModDecl m : j.mods) {
                        String id = m.legacyId.toLowerCase(Locale.ROOT);
                        if (own.contains(id)) continue;
                        String why = unfit.get(family).get(id);
                        // a mod no code of this family links to stays absent: its code would only reach it by reflection or by
                        // assuming its own version's classes, and neither can be checked here
                        if (why == null && !linked.get(family).contains(id)) continue;
                        if (why == null) fit.add(family.id() + ":" + id);
                        else notes.add(family.id() + " mods do not see " + m.legacyId + " (" + other.getKey().id() + "): its API differs, " + why);
                    }
                }
            }
        }
        if (EVERY_GAP) for (String gap : new TreeSet<>(GAPS)) notes.add("cross-version gap: " + gap);
        GAPS.clear();
        Result result = new Result(fit, owners, notes, implemented, classes, fills);
        write(cache, key, result, ahead);
        return result;
    }

    /**
     * The classes of hosted legacy jars (1.20.1 ones excluded: they are translated in place, so a native mod links to them as they are) that a native
     * 1.21.1 mod may call, by family ({@link NativeCrossCalls}). Unlike {@link #compute}, one legacy family is enough. A class two families hold, or one in
     * a package a native jar also defines ({@code natives}: such packages are relocated in the legacy jars, and the native mod's own copy answers), is left
     * out. So is a class outside the package roots of the jar's own mods (a bundled copy of another project's API or library, which the native mod
     * means as that project's own release), and one the game's class path already holds ({@code provided}). Nothing is judged for fit: whether the
     * native mod's calls link is found out when they are linked.
     */
    public static Result forNative(List<LegacyJar> jars, Set<String> nativePackages) {
        return forNative(jars, nativePackages, c -> false);
    }

    public static Result forNative(List<LegacyJar> jars, Set<String> nativePackages, java.util.function.Predicate<String> provided) {
        Map<String, LegacyVersion> owners = new HashMap<>();
        Map<String, LegacyJar> jarOf = new HashMap<>();
        Set<String> shared = new HashSet<>();
        for (LegacyJar j : jars) {
            if (j.version == null || j.version.family() == LegacyVersion.V1_20_1) continue;
            LegacyVersion family = j.version.family();
            List<String> roots = modRoots(j);
            for (String c : classNames(j)) {
                int slash = c.lastIndexOf('/');
                if (slash > 0 && nativePackages.contains(c.substring(0, slash))) continue;
                if (!roots.isEmpty() && roots.stream().noneMatch(c::startsWith)) continue;
                if (provided.test(c)) continue;
                LegacyVersion had = owners.putIfAbsent(c, family);
                if (had == null) jarOf.put(c, j);
                else if (had != family) shared.add(c);
            }
        }
        for (String c : shared) {
            owners.remove(c);
            jarOf.remove(c);
        }
        if (owners.isEmpty()) return Result.NONE;
        return new Result(Set.of(), owners, List.of(), Set.of(), new Classes(jarOf), Map.of());
    }

    /**
     * The package roots of a jar's own mods: the first two segments of each mod class's package ({@code li/cil/} for {@code li.cil.oc.OpenComputers}),
     * one for a one-segment package. Empty when the jar declares no mod class (a library jar: all of its classes are its own).
     */
    static List<String> modRoots(LegacyJar j) {
        List<String> out = new ArrayList<>();
        for (LegacyModDecl m : j.mods) {
            if (m.mainClass == null || m.mainClass.isBlank()) continue;
            String[] parts = m.mainClass.replace('.', '/').split("/");
            if (parts.length < 2) continue; // a class in the default package: no root to tell copies by
            int keep = Math.min(2, parts.length - 1);
            String root = String.join("/", java.util.Arrays.copyOf(parts, keep)) + "/";
            if (!out.contains(root)) out.add(root);
        }
        return out;
    }

    private static List<String> classNames(LegacyJar j) {
        List<String> out = new ArrayList<>();
        try (ZipFile zip = new ZipFile(j.existing().toFile())) {
            var en = zip.entries();
            while (en.hasMoreElements()) {
                String n = en.nextElement().getName();
                if (!n.endsWith(".class") || n.indexOf('/') <= 0 || n.startsWith("META-INF/")) continue;
                String c = n.substring(0, n.length() - ".class".length());
                if (!platform(c)) out.add(c);
            }
        } catch (IOException | RuntimeException e) {
            // unreadable: no classes
        }
        return out;
    }

    /** Game, loader and library packages some jars bundle copies of: never another version's mod classes (each version links its own). */
    private static final String[] PLATFORM = {"net/minecraft/", "net/minecraftforge/", "cpw/mods/", "java/", "javax/", "com/google/", "org/apache/", "scala/",
            "kotlin/", "org/objectweb/", "io/netty/", "org/lwjgl/", "paulscode/", "com/mojang/", "org/slf4j/", "it/unimi/", "org/spongepowered/", "gnu/trove/"};

    private static boolean platform(String c) {
        for (String p : PLATFORM) if (c.startsWith(p)) return true;
        return false;
    }

    /** Checks every reference a jar of {@code family} makes to a class of another family; missing members go to {@code bad} by the owning mod ids. */
    private static void scanJar(LegacyJar j, LegacyVersion family, Map<String, LegacyVersion> owners, Map<String, LegacyJar> jarOf,
            Map<String, ClassShape> shapes, Map<LegacyJar, ZipFile> open, Map<String, String> bad, Set<String> used, Classes classes, CrossFillTable fills,
            Set<String> implemented, ModPackages packages, Set<String> all, StrippedAhead ahead) {
        ZipFile zip = zip(j, open);
        if (zip == null) return;
        var en = zip.entries();
        while (en.hasMoreElements()) {
            ZipEntry entry = en.nextElement();
            if (!entry.getName().endsWith(".class")) continue;
            byte[] bytes;
            try (InputStream in = zip.getInputStream(entry)) {
                bytes = in.readAllBytes();
            } catch (IOException e) {
                continue;
            }
            ClassReader reader;
            try {
                reader = new ClassReader(bytes);
            } catch (RuntimeException e) {
                continue;
            }
            char[] buf = new char[Math.max(16, reader.getMaxStringLength())];
            List<String> reflectedNames = reflectedForeign(reader, bytes, buf, family, owners);
            Set<String> goneNames = goneClasses(reader, bytes, buf, packages, all);
            boolean linksForeign = referencesForeign(reader, bytes, buf, family, owners);
            if (ahead != null && (!reflectedNames.isEmpty() || !goneNames.isEmpty() || linksForeign)) {
                // judged as the translation leaves it: a handler for an event that exists nowhere is taken out and never runs
                byte[] kept = ahead.kept(j, fills, bytes);
                if (kept != bytes) {
                    bytes = kept;
                    reader = new ClassReader(bytes);
                    buf = new char[Math.max(16, reader.getMaxStringLength())];
                    reflectedNames = reflectedForeign(reader, bytes, buf, family, owners);
                    goneNames = goneClasses(reader, bytes, buf, packages, all);
                    linksForeign = referencesForeign(reader, bytes, buf, family, owners);
                }
            }
            // a class named in a string constant is reached by reflection: that mod stays absent unless every member asked for is there
            for (String reflected : reflectedNames) {
                if (reflectionFits(reader, reflected, classes)) continue;
                LegacyJar target = jarOf.get(reflected);
                if (target == null) continue;
                for (LegacyModDecl mod : target.mods)
                    gap(bad, mod, reflected.replace('/', '.') + " is reached by reflection (from " + entry.getName().replace(".class", "").replace('/', '.') + ")");
            }
            for (String gone : goneNames) {
                if (fills.classFor(gone) != null || fills.fillsMembersOf(gone) && unfilledMember(reader, bytes, buf, gone, fills) == null) continue;
                for (LegacyJar owner : packages.of(gone)) {
                    for (LegacyModDecl mod : owner.mods)
                        gap(bad, mod, gone.replace('/', '.') + " is missing (named by " + entry.getName().replace(".class", "").replace('/', '.') + ")");
                }
            }
            if (!linksForeign) continue;
            ClassNode node = new ClassNode();
            try {
                reader.accept(node, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
            } catch (RuntimeException e) {
                continue;
            }
            for (String parent : parents(node)) {
                if (foreign(parent, family, owners)) for (ClassNode p : classes.withParents(parent)) implemented.add(p.name);
            }
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    String owner, problem = null;
                    if (insn instanceof MethodInsnNode mi) {
                        owner = elementClass(mi.owner);
                        if (!foreign(owner, family, owners) || fills.classFor(owner) != null) continue;
                        if (!fills.fillsMember(owner, mi.name) && !folds(owner, mi, classes) && !hasMethod(owner, mi.name, Type.getArgumentTypes(mi.desc).length, mi.getOpcode() == Opcodes.INVOKESTATIC, jarOf, shapes, open))
                            problem = owner.replace('/', '.') + "." + mi.name + " with " + Type.getArgumentTypes(mi.desc).length + " parameter(s) is missing";
                    } else if (insn instanceof FieldInsnNode fi) {
                        owner = elementClass(fi.owner);
                        if (!foreign(owner, family, owners) || fills.classFor(owner) != null) continue;
                        if (!fills.fillsMember(owner, fi.name) && !hasField(owner, fi.name, jarOf, shapes, open)) problem = "field " + owner.replace('/', '.') + "." + fi.name + " is missing";
                    } else {
                        continue;
                    }
                    LegacyJar target = jarOf.get(owner);
                    if (target == null) continue;
                    for (LegacyModDecl mod : target.mods) used.add(mod.legacyId.toLowerCase(Locale.ROOT));
                    if (problem == null) continue;
                    for (LegacyModDecl mod : target.mods) gap(bad, mod, problem + " (called from " + node.name.replace('/', '.') + ")");
                }
            }
        }
    }

    /**
     * The packages that are the other families' mods' own.
     *
     * @param trees  each main class's package, with everything below it
     * @param single packages beside it that hold classes of the same jar ({@code thaumcraft/api/aspects/} beside {@code thaumcraft/common/})
     * @param holds  for the jars that have a tree in common (the modules of one mod), the packages each has classes in or below
     */
    record ModPackages(Map<String, Set<LegacyJar>> trees, Map<String, Set<LegacyJar>> single, Map<LegacyJar, Set<String>> holds) {
        /** The jars whose own package {@code name} would lie in. */
        Set<LegacyJar> of(String name) {
            Set<LegacyJar> out = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (var p : trees.entrySet()) if (name.startsWith(p.getKey())) out.addAll(closest(name, p.getKey(), p.getValue()));
            out.addAll(single.getOrDefault(name.substring(0, name.lastIndexOf('/') + 1), Set.of()));
            return out;
        }

        /** Of the jars that share a tree, those with classes in the innermost package around {@code name} that any of them has classes in. */
        private Set<LegacyJar> closest(String name, String tree, Set<LegacyJar> jars) {
            if (jars.size() < 2) return jars;
            for (int end = name.lastIndexOf('/'); end >= tree.length(); end = name.lastIndexOf('/', end - 1)) {
                String p = name.substring(0, end + 1);
                Set<LegacyJar> in = new LinkedHashSet<>(jars);
                in.removeIf(j -> !holds.getOrDefault(j, Set.of()).contains(p));
                if (!in.isEmpty()) return in;
            }
            return jars;
        }

        boolean has(String name) {
            return single.containsKey(name.substring(0, name.lastIndexOf('/') + 1)) || trees.keySet().stream().anyMatch(name::startsWith);
        }
    }

    /**
     * Leading segments authors who have nothing to do with each other share ({@code com/github/}, {@code net/mcreator/}): the first name below them tells
     * whose a package is.
     */
    private static final Set<String> COMMON_ROOTS = Set.of("com", "net", "org", "io", "me", "mods", "mod", "info", "de", "fr", "uk", "eu", "nl", "ru", "pl",
            "co", "it", "ch", "li", "tv", "us", "ca", "cn", "br", "jp", "se", "no", "au", "at", "be", "cz", "dk", "es", "fi", "minecraft", "forge",
            "dev", "xyz", "gg", "kr", "link", "tk", "top", "github", "mcreator");

    /** The start of the packages the author of {@code main} uses: up to the first segment that is not a common one, or null when there is none. */
    private static String authorRoot(String main) {
        for (int start = 0, end; (end = main.indexOf('/', start)) >= 0; start = end + 1) {
            if (!COMMON_ROOTS.contains(main.substring(start, end))) return main.substring(0, end + 1);
        }
        return null;
    }

    /**
     * The packages of the other families' mods, with the jar: a class named there that no jar holds was in the release the caller was written for and is
     * gone from the installed one. {@code com.author}, {@code com.github.author} and one-segment packages are no mod's own tree and left out. A package
     * several jars have classes in (a bundled copy of another project's API) is that of the mod whose main class lies nearest, and of all of them when
     * none is nearer: never of the one that happens to come first.
     */
    static ModPackages modPackages(Map<LegacyVersion, List<LegacyJar>> byFamily, LegacyVersion family, Map<String, LegacyVersion> owners,
            Map<LegacyJar, List<String>> namesOf) {
        Map<String, Set<LegacyJar>> single = new HashMap<>(), trees = new HashMap<>();
        for (var e : byFamily.entrySet()) {
            if (e.getKey() == family) continue;
            for (LegacyJar j : e.getValue()) {
                List<String> roots = j.mods.stream().filter(m -> m.mainClass != null).map(m -> authorRoot(m.mainClass.replace('.', '/')))
                        .filter(java.util.Objects::nonNull).distinct().toList();
                for (String c : namesOf.getOrDefault(j, List.of())) {
                    if (!owners.containsKey(c) || c.endsWith("/package-info")) continue; // a package with nothing but its note holds no API
                    if (roots.stream().anyMatch(c::startsWith)) single.computeIfAbsent(c.substring(0, c.lastIndexOf('/') + 1), p -> new LinkedHashSet<>()).add(j);
                }
                for (LegacyModDecl m : j.mods) {
                    String main = m.mainClass == null ? "" : m.mainClass.replace('.', '/');
                    int end = main.lastIndexOf('/');
                    int segments = end < 0 ? 0 : main.substring(0, end).split("/").length;
                    String author = authorRoot(main);
                    if (segments >= (main.indexOf('/') <= 4 ? 3 : 2) && author != null && end + 1 > author.length() && !platform(main))
                        trees.computeIfAbsent(main.substring(0, end + 1), p -> new LinkedHashSet<>()).add(j);
                }
            }
        }
        single.forEach((p, jars) -> {
            if (jars.size() < 2) return;
            int nearest = jars.stream().mapToInt(j -> nearness(p, j)).max().orElse(0);
            jars.removeIf(j -> nearness(p, j) < nearest);
        });
        Map<LegacyJar, Set<String>> holds = new java.util.IdentityHashMap<>();
        for (Set<LegacyJar> jars : trees.values()) {
            if (jars.size() < 2) continue;
            for (LegacyJar j : jars) holds.computeIfAbsent(j, k -> {
                Set<String> out = new HashSet<>();
                for (String c : namesOf.getOrDefault(k, List.of())) {
                    for (int end = c.lastIndexOf('/'); end > 0 && out.add(c.substring(0, end + 1)); end = c.lastIndexOf('/', end - 1)) { }
                }
                return out;
            });
        }
        return new ModPackages(trees, single, holds);
    }

    /** How many leading segments the package shares with that of a main class of the jar. */
    private static int nearness(String pkg, LegacyJar jar) {
        String[] want = pkg.split("/");
        int best = 0;
        for (LegacyModDecl m : jar.mods) {
            if (m.mainClass == null) continue;
            String[] main = m.mainClass.replace('.', '/').split("/");
            int n = 0;
            while (n < want.length && n < main.length - 1 && want[n].equals(main[n])) n++;
            best = Math.max(best, n);
        }
        return best;
    }

    /**
     * The classes of {@code packages} this class uses and no jar holds. Named alone is not used: the outer class of a nested one it calls stands in its
     * InnerClasses list and is never looked up, and an interface no installed mod has is taken off the class ({@code OptionalStripper}).
     */
    private static Set<String> goneClasses(ClassReader reader, byte[] bytes, char[] buf, ModPackages packages, Set<String> all) {
        Set<String> out = null;
        for (int i = 1; i < reader.getItemCount(); i++) {
            int off = reader.getItem(i);
            if (off <= 0 || bytes[off - 1] != 7) continue; // CONSTANT_Class
            String n;
            try {
                n = elementClass(reader.readUTF8(off, buf));
            } catch (RuntimeException e) {
                continue;
            }
            if (all.contains(n) || !packages.has(n)) continue;
            if (out == null) out = new TreeSet<>();
            out.add(n);
        }
        if (out == null) return Set.of();
        try {
            ClassNode node = new ClassNode();
            reader.accept(node, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
            out.retainAll(uses(node, packages));
        } catch (RuntimeException e) {
            // unreadable: every name counts
        }
        return out;
    }

    /** The classes the code of {@code node} needs: its superclass, those its instructions and handlers name, and those in the signatures of members of {@code packages}. */
    private static Set<String> uses(ClassNode node, ModPackages packages) {
        Set<String> out = new java.util.HashSet<>();
        if (node.superName != null) out.add(node.superName);
        for (MethodNode m : node.methods) {
            for (var t : m.tryCatchBlocks) if (t.type != null) out.add(t.type);
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode mi) {
                    member(mi.owner, mi.desc, packages, out);
                } else if (insn instanceof FieldInsnNode fi) {
                    member(fi.owner, fi.desc, packages, out);
                } else if (insn instanceof org.objectweb.asm.tree.TypeInsnNode ti) {
                    out.add(elementClass(ti.desc));
                } else if (insn instanceof org.objectweb.asm.tree.MultiANewArrayInsnNode mn) {
                    out.add(elementClass(mn.desc));
                } else if (insn instanceof org.objectweb.asm.tree.LdcInsnNode ldc) {
                    constant(ldc.cst, packages, out);
                } else if (insn instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy) {
                    types(Type.getMethodType(indy.desc), out);
                    for (Object arg : indy.bsmArgs) constant(arg, packages, out);
                }
            }
        }
        return out;
    }

    private static void member(String owner, String desc, ModPackages packages, Set<String> out) {
        String c = elementClass(owner);
        out.add(c);
        if (c.indexOf('/') > 0 && packages.has(c)) types(Type.getType(desc), out);
    }

    private static void constant(Object value, ModPackages packages, Set<String> out) {
        if (value instanceof Type t) types(t, out);
        else if (value instanceof org.objectweb.asm.Handle h) member(h.getOwner(), h.getDesc(), packages, out);
    }

    private static void types(Type t, Set<String> out) {
        if (t.getSort() == Type.METHOD) {
            types(t.getReturnType(), out);
            for (Type a : t.getArgumentTypes()) types(a, out);
        } else if (t.getSort() == Type.ARRAY) {
            types(t.getElementType(), out);
        } else if (t.getSort() == Type.OBJECT) {
            out.add(t.getInternalName());
        }
    }

    /** The first member of {@code owner} the constant pool refers to that no row fills, or null. */
    private static String unfilledMember(ClassReader reader, byte[] bytes, char[] buf, String owner, CrossFillTable fills) {
        for (int i = 1; i < reader.getItemCount(); i++) {
            int off = reader.getItem(i);
            if (off <= 0 || bytes[off - 1] < 9 || bytes[off - 1] > 11) continue; // CONSTANT_Fieldref, Methodref, InterfaceMethodref
            if (!owner.equals(reader.readClass(off, buf))) continue;
            String name = reader.readUTF8(reader.getItem(reader.readUnsignedShort(off + 2)), buf);
            if (!fills.fillsMember(owner, name) && fills.staticField(owner, name) == null) return name;
        }
        return null;
    }

    private static final Set<String> FINDERS = Set.of("getConstructor", "getDeclaredConstructor", "getMethod", "getDeclaredMethod", "getField", "getDeclaredField");

    /**
     * Whether every method that loads {@code owner} by name looks up only members it has, each in the plain shape a compiler writes
     * ({@code Class.forName("...").getX("name", A.class, B.class)}); anything else is unproven. A name no class-loading call takes (a coremod's
     * target class, returned by its tweak) is data and fits, unless the class also loads classes by names it computes.
     */
    static boolean reflectionFits(ClassReader reader, String owner, Classes classes) {
        ClassNode node = new ClassNode();
        reader.accept(node, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
        // a class that loads classes by names it computes may load this one by its name: unproven
        boolean loadsComputedNames = false;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode mi && loadsClass(mi) && !(previous(insn) instanceof org.objectweb.asm.tree.LdcInsnNode)) loadsComputedNames = true;
            }
        }
        boolean found = false, named = false;
        for (MethodNode m : node.methods) {
            boolean here = false;
            for (AbstractInsnNode insn : m.instructions) {
                if (!(insn instanceof org.objectweb.asm.tree.LdcInsnNode ldc) || !(ldc.cst instanceof String s) || !s.replace('.', '/').equals(owner)) continue;
                named = true;
                AbstractInsnNode next = insn.getNext();
                if (next instanceof MethodInsnNode load && load.owner.equals("java/lang/Class") && load.name.equals("forName") && load.desc.startsWith("(Ljava/lang/String;)")) {
                    here = true;
                } else if (next instanceof MethodInsnNode load && loadsClass(load)) {
                    return false; // loaded another way (a class loader's loadClass): unproven
                }
                // otherwise the name is data, not a reference (a coremod's target class, a log line): it cannot fail to link
            }
            if (!here) continue;
            boolean any = false;
            String name = null;
            StringBuilder types = new StringBuilder();
            boolean plain = false;
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof org.objectweb.asm.tree.LdcInsnNode ldc && ldc.cst instanceof String s) {
                    if (s.replace('.', '/').equals(owner)) {
                        types.setLength(0);
                        plain = true;
                    } else {
                        name = s;
                    }
                } else if (insn instanceof org.objectweb.asm.tree.LdcInsnNode ldc && ldc.cst instanceof Type t) {
                    types.append(t.getDescriptor());
                } else if (insn instanceof FieldInsnNode f && f.name.equals("TYPE") && f.owner.startsWith("java/lang/")) {
                    types.append(primitive(f.owner));
                } else if (insn instanceof MethodInsnNode mi && mi.owner.equals("java/lang/Class") && FINDERS.contains(mi.name)) {
                    if (!plain || !has(owner, mi.name, name, types.toString(), classes)) return false;
                    any = true;
                    types.setLength(0);
                    name = null;
                } else if (insn instanceof MethodInsnNode mi && mi.owner.equals("java/lang/Class") && mi.name.startsWith("getDeclared")) {
                    return false; // all members, then by position or type
                }
            }
            if (!any) return false;
            found = true;
        }
        return found || named && !loadsComputedNames;
    }

    /** {@code Class.forName(name...)} or a class loader's {@code loadClass(name...)}. */
    private static boolean loadsClass(MethodInsnNode mi) {
        if (!mi.desc.startsWith("(Ljava/lang/String;")) return false;
        return mi.owner.equals("java/lang/Class") && mi.name.equals("forName") || mi.name.equals("loadClass") || mi.name.equals("findClass");
    }

    private static AbstractInsnNode previous(AbstractInsnNode insn) {
        AbstractInsnNode p = insn.getPrevious();
        while (p != null && p.getOpcode() < 0) p = p.getPrevious(); // labels and line numbers
        return p;
    }

    private static boolean has(String owner, String finder, String name, String types, Classes classes) {
        if (finder.endsWith("Field")) return name != null && classes.withParents(owner).stream().anyMatch(c -> c.fields.stream().anyMatch(f -> f.name.equals(name)));
        boolean constructor = finder.endsWith("Constructor");
        if (!constructor && name == null) return false;
        String desc = "(" + types + ")V";
        for (ClassNode c : constructor ? java.util.stream.Stream.ofNullable(classes.get(owner)).toList() : classes.withParents(owner)) {
            for (MethodNode m : c.methods) {
                if (m.name.equals(constructor ? "<init>" : name) && (m.desc.startsWith("(" + types + ")") || CrossShape.fits(desc, m.desc))) return true;
            }
        }
        return false;
    }

    private static String primitive(String box) {
        return switch (box) {
            case "java/lang/Integer" -> "I";
            case "java/lang/Boolean" -> "Z";
            case "java/lang/Long" -> "J";
            case "java/lang/Float" -> "F";
            case "java/lang/Double" -> "D";
            case "java/lang/Byte" -> "B";
            case "java/lang/Short" -> "S";
            case "java/lang/Character" -> "C";
            default -> "V";
        };
    }

    private static List<String> parents(ClassNode node) {
        List<String> out = new ArrayList<>(node.interfaces);
        if (node.superName != null) out.add(node.superName);
        return out;
    }

    /** Whether the class has the method with the same parameters in its own version's shape (a position as three ints, ...). */
    private static boolean folds(String owner, MethodInsnNode call, Classes classes) {
        List<ClassNode> in = call.name.equals("<init>") ? java.util.stream.Stream.ofNullable(classes.get(owner)).toList() : classes.withParents(owner);
        for (ClassNode c : in) {
            for (MethodNode m : c.methods) {
                if (m.name.equals(call.name) && ((m.access & Opcodes.ACC_STATIC) != 0) == (call.getOpcode() == Opcodes.INVOKESTATIC) && CrossShape.fits(call.desc, m.desc)) return true;
            }
        }
        return false;
    }

    private static String elementClass(String owner) {
        if (!owner.startsWith("[")) return owner;
        Type t = Type.getType(owner).getElementType();
        return t.getSort() == Type.OBJECT ? t.getInternalName() : owner;
    }

    private static boolean foreign(String name, LegacyVersion family, Map<String, LegacyVersion> owners) {
        LegacyVersion v = owners.get(name);
        return v != null && v != family;
    }

    /** Whether the constant pool names a class only another family holds (cheap: no code is parsed). */
    private static boolean referencesForeign(ClassReader reader, byte[] bytes, char[] buf, LegacyVersion family, Map<String, LegacyVersion> owners) {
        for (int i = 1; i < reader.getItemCount(); i++) {
            int off = reader.getItem(i);
            if (off <= 0 || bytes[off - 1] != 7) continue; // CONSTANT_Class
            String n;
            try {
                n = reader.readUTF8(off, buf);
            } catch (RuntimeException e) {
                continue;
            }
            if (n != null && foreign(elementClass(n), family, owners)) return true;
        }
        return false;
    }

    /** Classes of another family named in string constants (dotted or slashed), as internal names. */
    private static List<String> reflectedForeign(ClassReader reader, byte[] bytes, char[] buf, LegacyVersion family, Map<String, LegacyVersion> owners) {
        List<String> out = null;
        for (int i = 1; i < reader.getItemCount(); i++) {
            int off = reader.getItem(i);
            if (off <= 0 || bytes[off - 1] != 8) continue; // CONSTANT_String
            String n;
            try {
                n = reader.readUTF8(off, buf);
            } catch (RuntimeException e) {
                continue;
            }
            if (n == null || n.isEmpty() || n.length() > 200 || n.indexOf(' ') >= 0) continue;
            String internal = n.replace('.', '/');
            if (!foreign(internal, family, owners)) continue;
            if (out == null) out = new ArrayList<>();
            out.add(internal);
        }
        return out == null ? List.of() : out;
    }

    // ---- the referenced side ----

    /** Methods (name -> arities, static ones marked) and fields of one class, plus its parents. */
    private record ClassShape(String superName, List<String> interfaces, Map<String, Set<String>> methods, Set<String> fields) {}

    private static ClassShape shape(String name, Map<String, LegacyJar> jarOf, Map<String, ClassShape> shapes, Map<LegacyJar, ZipFile> open) {
        if (shapes.containsKey(name)) return shapes.get(name);
        ClassShape out = null;
        LegacyJar j = jarOf.get(name);
        ZipFile zip = j == null ? null : zip(j, open);
        if (zip != null) {
            ZipEntry e = zip.getEntry(name + ".class");
            if (e != null) {
                try (InputStream in = zip.getInputStream(e)) {
                    ClassNode node = new ClassNode();
                    new ClassReader(in.readAllBytes()).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    Map<String, Set<String>> methods = new HashMap<>();
                    for (MethodNode m : node.methods)
                        methods.computeIfAbsent(m.name, k -> new HashSet<>()).add(((m.access & Opcodes.ACC_STATIC) != 0 ? "s" : "") + Type.getArgumentTypes(m.desc).length);
                    Set<String> fields = new HashSet<>();
                    for (FieldNode f : node.fields) fields.add(f.name);
                    out = new ClassShape(node.superName, node.interfaces, methods, fields);
                } catch (IOException | RuntimeException ex) {
                    out = null;
                }
            }
        }
        shapes.put(name, out);
        return out;
    }

    /** True when found, or when an ancestor is not a mod class (Minecraft, a library: assumed to have it, absence is not proven). */
    private static boolean hasMethod(String owner, String name, int arity, boolean isStatic, Map<String, LegacyJar> jarOf, Map<String, ClassShape> shapes,
            Map<LegacyJar, ZipFile> open) {
        String want = (isStatic ? "s" : "") + arity;
        List<String> todo = new ArrayList<>(List.of(owner));
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < todo.size(); i++) {
            String c = todo.get(i);
            if (c == null || !seen.add(c)) continue;
            ClassShape s = shape(c, jarOf, shapes, open);
            if (s == null) return true;
            Set<String> arities = s.methods.get(name);
            if (arities != null && (arities.contains(want) || name.equals("<init>") && arities.contains(String.valueOf(arity)))) return true;
            if (name.equals("<init>")) return false; // constructors are not inherited
            todo.add(s.superName);
            todo.addAll(s.interfaces);
        }
        return false;
    }

    private static boolean hasField(String owner, String name, Map<String, LegacyJar> jarOf, Map<String, ClassShape> shapes, Map<LegacyJar, ZipFile> open) {
        List<String> todo = new ArrayList<>(List.of(owner));
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < todo.size(); i++) {
            String c = todo.get(i);
            if (c == null || !seen.add(c)) continue;
            ClassShape s = shape(c, jarOf, shapes, open);
            if (s == null) return true;
            if (s.fields.contains(name)) return true;
            todo.add(s.superName);
            todo.addAll(s.interfaces);
        }
        return false;
    }

    private static ZipFile zip(LegacyJar j, Map<LegacyJar, ZipFile> open) {
        if (open.containsKey(j)) return open.get(j);
        ZipFile z;
        try {
            z = new ZipFile(j.existing().toFile());
        } catch (IOException | RuntimeException e) {
            z = null;
        }
        open.put(j, z);
        return z;
    }

    /** The loading window's bar ("Checking legacy mods across versions (3/40): file.jar"); cosmetic, failures ignored. */
    private static final class Bar {
        private net.neoforged.fml.loading.progress.ProgressMeter meter;
        private final int total;
        private int done;

        Bar(int total) {
            this.total = total;
            try {
                meter = net.neoforged.fml.loading.progress.StartupNotificationManager.addProgressBar("Checking legacy mods across versions", total);
            } catch (RuntimeException | LinkageError e) {
                meter = null;
            }
        }

        void next(String file) {
            if (meter == null) return;
            try {
                if (done > 0) meter.increment();
                done++;
                meter.label("Checking legacy mods across versions (" + Math.min(done, total) + "/" + total + "): " + file);
            } catch (RuntimeException | LinkageError e) {
                meter = null;
            }
        }

        void close() {
            if (meter == null) return;
            try {
                meter.complete();
                net.neoforged.fml.loading.progress.StartupNotificationManager.popBar(meter);
            } catch (RuntimeException | LinkageError ignored) {
                // cosmetic
            }
            meter = null;
        }
    }

    // ---- cache ----

    private static String key(Map<LegacyVersion, List<LegacyJar>> byFamily, Map<LegacyVersion, CrossFillTable> fills) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(FORMAT.getBytes(StandardCharsets.UTF_8));
            List<String> lines = new ArrayList<>();
            fills.forEach((f, t) -> lines.add("fills " + f.id() + " " + t.fingerprint()));
            for (var e : byFamily.entrySet()) {
                for (LegacyJar j : e.getValue()) {
                    Path p = j.existing();
                    long size = -1, time = -1;
                    try {
                        size = Files.size(p);
                        time = Files.getLastModifiedTime(p).toMillis();
                    } catch (IOException | RuntimeException ignored) {
                        // keyed by name only
                    }
                    lines.add(e.getKey().id() + "|" + p.toAbsolutePath() + "|" + size + "|" + time);
                }
            }
            lines.sort(Comparator.naturalOrder());
            for (String l : lines) md.update((l + "\n").getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(md.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Result read(Path cache, String key, Map<String, LegacyVersion> owners, Classes classes, Map<LegacyVersion, CrossFillTable> fills,
            List<LegacyJar> jars, StrippedAhead ahead) {
        if (cache == null || !Files.isRegularFile(cache)) return null;
        try {
            List<String> lines = Files.readAllLines(cache, StandardCharsets.UTF_8);
            if (lines.isEmpty() || !lines.get(0).equals(key)) return null;
            Set<String> fit = new LinkedHashSet<>(), implemented = new TreeSet<>();
            List<String> notes = new ArrayList<>();
            for (String l : lines.subList(1, lines.size())) {
                if (l.startsWith("fit\t")) fit.add(l.substring(4));
                else if (l.startsWith("note\t")) notes.add(l.substring(5));
                else if (l.startsWith("implemented\t")) implemented.add(l.substring(12));
                else if (l.startsWith("absent\t") && (ahead == null || !ahead.holds(l.substring(7), jars, fills))) return null;
            }
            return new Result(fit, owners, notes, implemented, classes, fills);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static void write(Path cache, String key, Result r, StrippedAhead ahead) {
        if (cache == null) return;
        StringBuilder sb = new StringBuilder(key).append('\n');
        for (String f : r.fit) sb.append("fit\t").append(f).append('\n');
        for (String n : r.implemented) sb.append("implemented\t").append(n).append('\n');
        for (String n : r.notes) sb.append("note\t").append(n.replace('\n', ' ')).append('\n');
        // what the key does not hold: which classes the modern mods and this build of the layer lack
        if (ahead != null) for (String a : ahead.answers()) sb.append("absent\t").append(a).append('\n');
        try {
            Files.createDirectories(cache.getParent());
            Files.writeString(cache, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException ignored) {
            // computed again next time
        }
    }
}
