package org.kylebeep.legacyconnector.loader;

import cpw.mods.modlauncher.api.ITransformer;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforgespi.coremod.ICoreMod;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.locating.IModFile;
import org.kylebeep.legacyconnector.loader.meta.ModMetadataGenerator;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A mod that asks FML whether another mod is there hears "yes" only from a release that can answer it. FML's lists know a mod by its id alone, and a
 * mod hosted for another Minecraft version has the same id as the release the asker was written with: a 1.20.1 mod that asks for a mod which is here as
 * its 1.12.2 release went on to use classes that exist nowhere, and failed. The mods of 1.12.2 and older ask the shims' own loader, which already tells the
 * versions apart ({@code LegacyMods.crossVersionLinkable}); this is for those that ask FML itself: the mods translated in place (1.13 to 1.20.1) and
 * native ones. (An old mod whose id a native jar of the mods folder declares as a dependency gets another FML id altogether, {@code quark_legacy}.)
 *
 * <p>The evidence is the asker's own code. Of the classes it names, those in a package named after the asked mod ({@link #owner}) have to be in some
 * installed file. When one is in none, its integration is for another release, and the asker (no other mod) hears that the mod is absent. An asker that names
 * no class of the mod (it asks for a texture or a recipe) and one whose classes are all there hear "yes" as before, and so does one that requires the
 * mod: it can't run without.
 *
 * <p>FML answers {@code isLoaded}, {@code getModContainerById} and {@code getModFileById} from maps by id. {@link Answers} stands in their place, here in
 * the {@code LoadingModList} (mixin plugins ask it before the game starts) and, through the runtime's {@code AskedModList}, in the {@code ModList}. So a
 * question that reaches FML through a library's own {@code isModLoaded(String)} is answered the same way. Only the ids of such mods cost a look at the caller.
 */
public final class AskedMods implements ICoreMod {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    /** Bump when what {@link Jar#named} collects changes. */
    private static final String FORMAT = "asked-mods 1";
    private static final String CACHE = "asked-mods.txt";

    /** One file of the game's module layer. */
    interface Jar {
        /** The name of its module. */
        String module();

        /** Its mods' FML ids. */
        Set<String> ids();

        /** The version family of a translated jar ("1.12.2", "1.20.1"), empty for a native one. */
        String family();

        /** The mods it can't run without. */
        Set<String> required();

        boolean has(String internalName);

        /** The packages its classes are in ({@code a.b.c}). */
        Set<String> packages();

        /** The classes its code names that {@link #owner} gives to one of {@code names}. */
        Set<String> named(Set<String> names);
    }

    /** What one asker is not told, and the evidence. */
    record Absent(String asker, String module, String id, String family, Set<String> missing) {}

    /** No transformer; FML asks for them once the mod files are sorted and before any class of a mod is loaded. */
    @Override
    public Iterable<? extends ITransformer<?>> getTransformers() {
        if ("false".equalsIgnoreCase(LoaderFlags.ASKED_MODS.get())) return List.of();
        try {
            LoadingModList list = LoadingModList.get();
            if (list != null) install(list);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // every id is answered as FML does
            LOG.warn("Legacy Connector: could not tell the mods of other Minecraft versions apart for mods that ask for them: {}", e.toString());
        }
        return List.of();
    }

    private static void install(LoadingModList list) throws ReflectiveOperationException {
        List<Jar> jars = new ArrayList<>();
        Cache cache = new Cache(FMLPaths.GAMEDIR.get().resolve(".legacyconnector").resolve("cache").resolve(CACHE));
        for (IModFileInfo info : list.getModFiles()) jars.add(new FileJar(info, cache));
        ClassLoader game = AskedMods.class.getClassLoader();
        List<Absent> absent = absent(jars, c -> game.getResource(c + ".class") != null);
        cache.write();
        if (absent.isEmpty()) return;
        for (String line : report(absent)) LOG.info("Legacy Connector: {}", line);
        wrap(list, absent);
    }

    /** Puts {@link Answers} into the list. */
    static void wrap(LoadingModList list, Collection<Absent> absent) throws ReflectiveOperationException {
        Field f = LoadingModList.class.getDeclaredField("fileById");
        f.setAccessible(true);
        f.set(list, Answers.of((Map<?, ?>) f.get(list), absent));
    }

    static List<String> report(List<Absent> absent) {
        List<String> out = new ArrayList<>();
        for (Absent a : absent) {
            out.add(a.asker() + " does not see " + a.id() + ": the one here is for " + a.family() + " and " + a.missing().size()
                    + " class(es) " + a.asker() + " names are in no installed file, first " + a.missing().iterator().next().replace('/', '.'));
        }
        return out;
    }

    /** @param provided classes of the game's own class path */
    static List<Absent> absent(List<Jar> jars, Predicate<String> provided) {
        Map<String, String> hosted = new TreeMap<>(); // id -> family
        Map<String, Jar> jarOf = new HashMap<>();
        for (Jar j : jars) {
            if (j.family().isEmpty()) continue;
            for (String id : j.ids()) {
                hosted.put(id, j.family());
                jarOf.put(id, j);
            }
        }
        if (hosted.isEmpty()) return List.of();
        Map<String, Map<String, String>> askedBy = new HashMap<>(); // an asker's family -> plain name of a mod of another family -> its id
        List<List<Absent>> found = jars.parallelStream().map(j -> {
            if (isOurs(j) || j.ids().isEmpty() || !j.family().isEmpty() && !j.family().equals(LegacyVersion.V1_20_1.id())) return List.<Absent>of();
            Map<String, String> names;
            synchronized (askedBy) {
                names = askedBy.computeIfAbsent(j.family(), f -> otherFamilies(hosted, f));
            }
            if (names.isEmpty()) return List.<Absent>of();
            Map<String, Set<String>> missing = new TreeMap<>();
            for (String c : j.named(names.keySet())) {
                String id = names.get(owner(c, names.keySet()));
                if (id == null || j.ids().contains(id) || j.required().contains(id)) continue;
                if (!there(c, jars) && !provided.test(c) && !authors(c, id, jarOf.get(id).packages())) missing.computeIfAbsent(id, i -> new TreeSet<>()).add(c);
            }
            List<Absent> out = new ArrayList<>();
            missing.forEach((id, classes) -> out.add(new Absent(j.ids().iterator().next(), j.module(), id, hosted.get(id), classes)));
            return out;
        }).toList();
        return found.stream().flatMap(List::stream).toList();
    }

    /** The layer itself and its addons: they mean the hosted mods, and ask for them by what they know of every release. */
    private static boolean isOurs(Jar j) {
        return j.ids().contains(ModMetadataGenerator.RUNTIME_MOD_ID) || j.family().isEmpty() && j.required().contains(ModMetadataGenerator.RUNTIME_MOD_ID);
    }

    private static Map<String, String> otherFamilies(Map<String, String> hosted, String family) {
        Map<String, String> out = new TreeMap<>();
        hosted.forEach((id, f) -> {
            if (!f.equals(family) && !GENERIC.contains(plain(id))) out.put(plain(id), id);
        });
        return out;
    }

    /**
     * Whether the part of the package that has the mod's name is its author's in truth, and the class another mod's of that author: all the mod's packages
     * there go on with its name once more ({@code dev/emi/emi/...}), this class's does not ({@code dev/emi/trinkets/...}).
     */
    static boolean authors(String c, String id, Set<String> packages) {
        String name = plain(id);
        int from = 0, to = c.indexOf('/');
        while (to > 0 && !plain(c.substring(from, to)).equals(name)) {
            from = to + 1;
            to = c.indexOf('/', from);
        }
        if (to < 0) return false;
        int next = c.indexOf('/', to + 1);
        if (next > 0 && plain(c.substring(to + 1, next)).equals(name)) return false;
        String prefix = c.substring(0, to).replace('/', '.');
        boolean any = false;
        for (String p : packages) {
            if (p.equals(prefix)) return false;
            if (!p.startsWith(prefix + ".")) continue;
            String rest = p.substring(prefix.length() + 1);
            int dot = rest.indexOf('.');
            if (!plain(dot < 0 ? rest : rest.substring(0, dot)).equals(name)) return false;
            any = true;
        }
        return any;
    }

    private static boolean there(String c, List<Jar> jars) {
        for (Jar j : jars) if (j.has(c)) return true;
        return false;
    }

    /** Words that are parts of anybody's package names and so name no mod. */
    private static final Set<String> GENERIC = Set.of("api", "base", "client", "common", "config", "core", "data", "fabric", "forge", "game", "impl", "lib", "library",
            "libs", "main", "minecraft", "mod", "mods", "neoforge", "network", "server", "util", "utils", "world");
    /** Below one of these a package is named after the mod it connects to, not after its own. */
    private static final Set<String> CONNECTING = Set.of("addon", "addons", "compat", "integration", "integrations", "module", "modules", "plugin", "plugins");

    static String plain(String id) {
        return id.replace("_", "").replace("-", "").toLowerCase(Locale.ROOT);
    }

    /**
     * Which of the mods ({@link #plain} ids) a class belongs to by its package, or null: {@code org/violetmoon/quark/...} is quark's. The mod's name is one of
     * the first three parts ({@code <domain>/<author>/<mod>}), of the first four behind {@code mods} or {@code minecraft}.
     */
    static String owner(String c, Set<String> names) {
        int from = 0;
        for (int i = 0, last = 3; i < last; i++) {
            int to = c.indexOf('/', from);
            if (to < 0) return null;
            String part = plain(c.substring(from, to));
            if (names.contains(part)) return part;
            if (CONNECTING.contains(part)) return null;
            if (i == 2 && (part.equals("mod") || part.equals("mods") || part.equals("minecraft"))) last = 4;
            from = to + 1;
        }
        return null;
    }

    /** Adds the classes a class file names ({@code CONSTANT_Class}) that {@link #owner} gives to one of {@code names}. */
    static void named(byte[] classFile, Set<String> names, Set<String> out) {
        ClassReader r;
        try {
            r = new ClassReader(classFile);
        } catch (RuntimeException notAClass) {
            return;
        }
        char[] buf = new char[r.getMaxStringLength()];
        for (int i = 1; i < r.getItemCount(); i++) {
            int off = r.getItem(i);
            if (off == 0 || classFile[off - 1] != 7) continue;
            String c = r.readUTF8(off, buf);
            if (c == null) continue;
            if (c.startsWith("[")) {
                int l = c.indexOf('L');
                if (l < 0) continue;
                c = c.substring(l + 1, c.length() - 1);
            }
            if (owner(c, names) != null) out.add(c);
        }
    }

    /**
     * FML's map by mod id, except for the askers a mod is absent for. The operator side puts the same answers in front of another map: that is how the
     * runtime, which sees no class of the loader, gives them to the {@code ModList}.
     */
    static final class Answers<V> extends AbstractMap<String, V> implements UnaryOperator<Map<String, V>> {
        private static final StackWalker STACK = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
        /** The layer's methods that only hand an old mod's question on to FML. */
        private static final Set<String> HANDS_ON = Set.of("legacyconnector.v1_20_1.Early1201", "legacyconnector.v1_20_1.ForgeApiTail1201",
                "org.kylebeep.legacyconnector.v1_16_5.migrate.EarlyMods1165", "org.kylebeep.legacyconnector.compat.architectury.EarlyArchitectury");

        /** Modules whose code calls into a mod but asks for no other one. */
        private static final Set<String> GAME = Set.of("minecraft", "neoforge", ModMetadataGenerator.RUNTIME_MOD_ID);

        private final Map<String, V> all;
        /** Whether a method that takes text names the id itself. */
        private final Map<String, Boolean> naming = new ConcurrentHashMap<>();
        /** Mod id to the modules, and to the mod ids, of those it is absent for. */
        private final Map<String, Set<String>> modules, askers;
        private final Function<Class<?>, String> moduleOf;

        Answers(Map<String, V> all, Map<String, Set<String>> modules, Map<String, Set<String>> askers, Function<Class<?>, String> moduleOf) {
            this.all = all;
            this.modules = modules;
            this.askers = askers;
            this.moduleOf = moduleOf;
        }

        @SuppressWarnings("unchecked")
        static <V> Answers<V> of(Map<?, ?> all, Collection<Absent> absent) {
            return of((Map<String, V>) all, absent, c -> c.getModule().getName());
        }

        static <V> Answers<V> of(Map<String, V> all, Collection<Absent> absent, Function<Class<?>, String> moduleOf) {
            Map<String, Set<String>> modules = new HashMap<>(), askers = new HashMap<>();
            for (Absent a : absent) {
                modules.computeIfAbsent(a.id(), i -> new HashSet<>()).add(a.module());
                askers.computeIfAbsent(a.id(), i -> new HashSet<>()).add(a.asker());
            }
            return new Answers<>(all, modules, askers, moduleOf);
        }

        @Override
        public Map<String, V> apply(Map<String, V> other) {
            return new Answers<>(other, modules, askers, moduleOf);
        }

        @Override
        public V get(Object id) {
            return absent(id) ? null : all.get(id);
        }

        @Override
        public boolean containsKey(Object id) {
            return !absent(id) && all.containsKey(id);
        }

        @Override
        public Set<Entry<String, V>> entrySet() {
            return all.entrySet();
        }

        @Override
        public int size() {
            return all.size();
        }

        private boolean absent(Object id) {
            Set<String> from = id == null ? null : modules.get(id);
            return from != null && STACK.walk(frames -> {
                boolean helper = false; // the asker's own isModLoaded(String) is on the way, and may have been called for somebody else
                for (var it = frames.iterator(); it.hasNext(); ) {
                    StackWalker.StackFrame f = it.next();
                    Class<?> c = f.getDeclaringClass();
                    String name = c.getName();
                    if (c == Answers.class || name.startsWith("java.") || name.startsWith("jdk.") || name.startsWith("net.neoforged.fml.") || HANDS_ON.contains(name)) continue;
                    String module = moduleOf.apply(c);
                    boolean its = from.contains(module) || mixedIn(f.getMethodName(), askers.get(id));
                    if (handsOn(f, (String) id)) helper |= its;
                    else return its || helper && (module == null || GAME.contains(module));
                }
                return helper;
            });
        }

        /** A mixin's method runs in the class it was put into; Mixin writes the mod id into its name ({@code handler$zza000$aether$render}). */
        private static boolean mixedIn(String method, Set<String> ids) {
            if (method.indexOf('$') >= 0) for (String part : method.split("\\$")) if (ids.contains(part)) return true;
            return false;
        }

        /** Whether the method only asks for the id it was given, as a library's {@code isModLoaded(String)} does: it takes text and does not name the mod itself. */
        private boolean handsOn(StackWalker.StackFrame f, String id) {
            var takes = f.getMethodType().parameterList();
            if (!takes.contains(String.class) && !takes.contains(String[].class)) return false;
            return !naming.computeIfAbsent(f.getDeclaringClass().getName() + "." + f.getMethodName() + f.getDescriptor() + " " + id,
                    k -> names(f.getDeclaringClass(), f.getMethodName(), f.getDescriptor(), id));
        }

        private static boolean names(Class<?> c, String method, String descriptor, String id) {
            boolean[] found = new boolean[1];
            try (InputStream in = c.getResourceAsStream(c.getName().substring(c.getName().lastIndexOf('.') + 1) + ".class")) {
                if (in == null) return false;
                new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                        if (!name.equals(method) || !desc.equals(descriptor)) return null;
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitLdcInsn(Object value) {
                                if (id.equals(value)) found[0] = true;
                            }
                        };
                    }
                }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            } catch (IOException | RuntimeException e) {
                return false;
            }
            return found[0];
        }
    }

    private static final class FileJar implements Jar {
        private final IModFile file;
        private final Cache cache;
        private final Set<String> ids = new java.util.LinkedHashSet<>(), required = new HashSet<>();
        private final String family, provenance;
        private volatile Set<String> packages;

        FileJar(IModFileInfo info, Cache cache) {
            this.file = info.getFile();
            this.cache = cache;
            for (IModInfo mod : info.getMods()) {
                ids.add(mod.getModId());
                for (IModInfo.ModVersion d : mod.getDependencies()) if (d.getType() == IModInfo.DependencyType.REQUIRED) required.add(d.getModId());
            }
            provenance = text(file.findResource(Provenance.RESOURCE.split("/")));
            String version = provenance.isEmpty() ? null
                    : com.google.gson.JsonParser.parseString(provenance).getAsJsonObject().get("legacyVersion").getAsString();
            LegacyVersion v = null;
            for (LegacyVersion l : LegacyVersion.values()) if (l.id().equals(version)) v = l;
            family = version == null ? "" : v == null ? version : v.family().id();
        }

        private static String text(Path p) {
            try {
                return Files.isRegularFile(p) ? Files.readString(p, StandardCharsets.UTF_8) : "";
            } catch (IOException e) {
                return "";
            }
        }

        @Override
        public String module() {
            return file.getSecureJar().name();
        }

        @Override
        public Set<String> ids() {
            return ids;
        }

        @Override
        public String family() {
            return family;
        }

        @Override
        public Set<String> required() {
            return required;
        }

        @Override
        public boolean has(String c) {
            int slash = c.lastIndexOf('/');
            return slash > 0 && packages().contains(c.substring(0, slash).replace('/', '.')) && Files.exists(file.findResource((c + ".class").split("/")));
        }

        @Override
        public Set<String> packages() {
            Set<String> in = packages;
            if (in == null) packages = in = file.getSecureJar().moduleDataProvider().descriptor().packages();
            return in;
        }

        /** What the file is, for the cache: a translation by its provenance (it says when it was made), another file by path, size and time; null: unknown. */
        private String key() {
            if (!provenance.isEmpty()) return org.kylebeep.legacyconnector.loader.transform.TranslationDeps.digest(provenance);
            try {
                Path p = file.getFilePath();
                return p.toUri() + "|" + Files.size(p) + "|" + Files.getLastModifiedTime(p).toMillis();
            } catch (IOException | RuntimeException e) {
                return null;
            }
        }

        @Override
        public Set<String> named(Set<String> names) {
            return cache.get(key(), names, () -> {
                Set<String> out = new TreeSet<>();
                try (var files = Files.walk(file.getSecureJar().getRootPath())) {
                    for (var it = files.iterator(); it.hasNext(); ) {
                        Path p = it.next();
                        if (!p.toString().endsWith(".class")) continue;
                        try (InputStream in = Files.newInputStream(p)) {
                            AskedMods.named(in.readAllBytes(), names, out);
                        }
                    }
                } catch (IOException | java.io.UncheckedIOException e) {
                    LOG.debug("Legacy Connector: could not read the classes of {}: {}", file.getFileName(), e.toString());
                    return null;
                }
                return out;
            });
        }
    }

    /** What {@link Jar#named} found, per file, for the same mods asked about: {@code <file>\t<names>\t<class,class,...>}. */
    static final class Cache {
        private final Path path;
        private final Map<String, Set<String>> known = new HashMap<>(), used = new ConcurrentHashMap<>();

        Cache(Path path) {
            this.path = path;
            try {
                List<String> lines = Files.isRegularFile(path) ? Files.readAllLines(path, StandardCharsets.UTF_8) : List.of();
                if (lines.isEmpty() || !lines.get(0).equals(FORMAT)) return;
                for (String l : lines.subList(1, lines.size())) {
                    int tab = l.lastIndexOf('\t');
                    if (tab > 0) known.put(l.substring(0, tab), tab == l.length() - 1 ? Set.of() : new TreeSet<>(List.of(l.substring(tab + 1).split(","))));
                }
            } catch (IOException | RuntimeException e) {
                known.clear();
            }
        }

        /** @param read null when the file can't be read: nothing is known then, and nothing is kept */
        Set<String> get(String file, Set<String> names, java.util.function.Supplier<Set<String>> read) {
            String key = file == null ? null
                    : file + "\t" + org.kylebeep.legacyconnector.loader.transform.TranslationDeps.digest(String.join(",", new TreeSet<>(names)));
            Set<String> out = key == null ? null : known.get(key);
            if (out == null) out = read.get();
            if (out == null) return Set.of();
            if (key != null) used.put(key, out);
            return out;
        }

        void write() {
            if (used.isEmpty() || used.equals(known)) return;
            StringBuilder sb = new StringBuilder(FORMAT).append('\n');
            new TreeMap<>(used).forEach((k, v) -> sb.append(k).append('\t').append(String.join(",", v)).append('\n'));
            try {
                Files.createDirectories(path.getParent());
                Path tmp = path.resolveSibling(CACHE + ".tmp");
                Files.writeString(tmp, sb, StandardCharsets.UTF_8);
                Files.move(tmp, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException | RuntimeException e) {
                LOG.debug("Legacy Connector: could not write {}: {}", path, e.toString());
            }
        }
    }
}
