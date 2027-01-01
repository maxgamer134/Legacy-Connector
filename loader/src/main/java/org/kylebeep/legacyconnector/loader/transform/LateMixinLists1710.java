package org.kylebeep.legacyconnector.loader.transform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

/**
 * Asks a 1.7.10 mod's late mixin loader ({@code @LateMixin class X implements ILateMixinLoader}) which mixins on other mods' classes apply. Such a config
 * has no list of its own: the mixin loader library asked the mod's code for it before the mods were constructed, with the ids of the installed mods, and the
 * answer depends on them, on the side and on the mod's settings. It is asked here with the same facts, before the translation, over the coremods' class
 * loader. The library's API is a stand-in (the nested types); the rules of its builders are those of its own classes. A loader that cannot be asked is named
 * in the mod's report, and its mixins on other mods' classes stay out.
 *
 * <p>The coremod's early list ({@code IEarlyMixinLoader}) is asked in the same way, for what its mixins change in the layer's classes
 * ({@link MixinsInPlace1710}); the run time asks the coremod itself again at every start for the handlers it calls at its places.
 */
public final class LateMixinLists1710 {
    private static final String API = "com/gtnewhorizon/gtnhmixins/";
    static final String LOADER = API + "ILateMixinLoader";
    static final String EARLY = API + "IEarlyMixinLoader";
    private static final String LATE = "L" + API + "LateMixin;";
    private static final String FML = "cpw/mods/fml/";
    private static final String PLUGIN = "org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin";
    private static final String SELF = "org/kylebeep/legacyconnector/loader/transform/LateMixinLists1710";
    private static final Map<String, String> STAND_INS = Map.ofEntries(
            Map.entry(LOADER, SELF + "$Late"),
            Map.entry(EARLY, SELF + "$Early"),
            Map.entry(API + "builders/IBaseTransformer", SELF + "$Base"),
            Map.entry(API + "builders/IBaseTransformer$Phase", SELF + "$Phase"),
            Map.entry(API + "builders/IBaseTransformer$Side", SELF + "$Side"),
            Map.entry(API + "builders/IMixins", SELF + "$Mixins"),
            Map.entry(API + "builders/ITransformers", SELF + "$Transformers"),
            Map.entry(API + "builders/AbstractBuilder", SELF + "$Builder"),
            Map.entry(API + "builders/MixinBuilder", SELF + "$MixinBuilder"),
            Map.entry(API + "builders/TransformerBuilder", SELF + "$TransformerBuilder"),
            Map.entry(API + "builders/ITargetMod", SELF + "$Target"),
            Map.entry(API + "builders/ITargetMod$Predicates", SELF + "$Predicates"),
            Map.entry(API + "builders/TargetModBuilder", SELF + "$TargetBuilder"),
            Map.entry("org/spongepowered/asm/mixin/MixinEnvironment", SELF + "$Environment"),
            Map.entry("org/spongepowered/asm/mixin/MixinEnvironment$Side", SELF + "$EnvironmentSide"),
            Map.entry("org/spongepowered/asm/mixin/MixinEnvironment$Phase", SELF + "$EnvironmentPhase"),
            Map.entry("org/spongepowered/asm/mixin/Mixins", SELF + "$Configs"),
            Map.entry("org/spongepowered/asm/launch/MixinBootstrap", SELF + "$Bootstrap"),
            Map.entry("ru/timeconqueror/spongemixins/MinecraftURLClassPath", SELF + "$ClassPath"),
            Map.entry(PLUGIN, "org/kylebeep/legacyconnector/loader/transform/MixinQueue$Plugin"),
            Map.entry("org/spongepowered/asm/service/MixinService", "org/kylebeep/legacyconnector/loader/transform/MixinQueue$Service"),
            Map.entry("org/spongepowered/asm/service/IMixinService", "org/kylebeep/legacyconnector/loader/transform/MixinQueue$Service"),
            Map.entry("org/spongepowered/asm/service/IClassBytecodeProvider", "org/kylebeep/legacyconnector/loader/transform/MixinQueue$Service"));
    /** The original answered while the game started; a loader that hangs must not stop that. */
    private static final long LIMIT_MILLIS = 30_000;

    /** What the stand-ins answer from; one jar is asked at a time. */
    private record Asked(LegacyModSet mods, Own classes, boolean client, Set<String> registered, String[] phase) {}
    private static volatile Asked asked;

    private final ClassLoader coremods;
    /** The class loader's own changes of every class it defines, and the coremods' transformers (name, bytes). */
    private final BiFunction<String, byte[], byte[]> prepare;

    LateMixinLists1710(ClassLoader coremods, BiFunction<String, byte[], byte[]> prepare) {
        this.coremods = coremods;
        this.prepare = prepare;
    }

    /** Whether the jar has a late mixin loader or a mixin config with a plugin; a jar without a mixin config beside its packages is not read. */
    static boolean asks(Path jar) {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            if (zip.stream().noneMatch(e -> e.getName().indexOf('/') < 0 && e.getName().endsWith(".json") && e.getName().contains("mixin"))) return false;
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                var e = en.nextElement();
                boolean config = e.getName().indexOf('/') < 0 && e.getName().endsWith(".json");
                if (!config && !e.getName().endsWith(".class") || e.getName().startsWith(API)) continue;
                try (InputStream in = zip.getInputStream(e)) {
                    byte[] b = in.readAllBytes();
                    if (config) {
                        if (ConfigPlugins.read(e.getName(), b) != null) return true;
                        continue;
                    }
                    if (has(b, LOADER) && !late(b).isEmpty()) return true;
                }
            }
        } catch (IOException | RuntimeException e) {
            return false; // reported where the jar is read for its translation
        }
        return false;
    }

    /** Whether the (translated or original) class is an early or a late mixin loader. */
    static boolean isLoader(ClassNode n) {
        return n.interfaces.stream().anyMatch(i -> i.endsWith(LOADER) || i.endsWith(EARLY));
    }

    private static String late(byte[] bytes) {
        ClassNode n = new ClassNode();
        new ClassReader(bytes).accept(n, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (!n.interfaces.contains(LOADER) || (n.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE)) != 0) return "";
        for (List<AnnotationNode> l : Arrays.asList(n.visibleAnnotations, n.invisibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) if (a.desc.equals(LATE)) return n.name;
        }
        return "";
    }

    private static boolean has(byte[] bytes, String text) {
        return AccessorCalls.indexOf(bytes, text.getBytes(StandardCharsets.UTF_8)) >= 0;
    }

    /**
     * @param plugin the jar's coremod plugin, or null: constructed first, as the mod's settings are often read there
     * @param plugins the coremod plugins of the set, which an early list is made from
     */
    public MixinQueue.Decisions decide(Path jar, String plugin, java.util.Collection<String> plugins, LegacyModSet mods, String side) {
        Map<String, byte[]> classes = new HashMap<>();
        List<ConfigPlugins.Config> configs = new ArrayList<>();
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                var e = en.nextElement();
                boolean config = e.getName().endsWith(".json") && !e.getName().startsWith("assets/") && !e.getName().startsWith("data/");
                if (!config && !e.getName().endsWith(".class")) continue;
                try (InputStream in = zip.getInputStream(e)) {
                    byte[] b = in.readAllBytes();
                    if (!config) classes.put(e.getName(), b);
                    else if (ConfigPlugins.read(e.getName(), b) instanceof ConfigPlugins.Config c) configs.add(c);
                }
            }
        } catch (IOException | RuntimeException e) {
            return new MixinQueue.Decisions(Set.of(), Map.of(), List.of("The mod's late mixin loader could not be read: " + e));
        }
        Set<String> coreMods = new LinkedHashSet<>(plugins);
        if (coremods.getResource("codechicken/lib/asm/ModularASMTransformer.class") != null) coreMods.add("codechicken.lib"); // as the library named it
        return decide(classes, configs, plugin, coreMods, mods, !"SERVER".equals(side));
    }

    private MixinQueue.Decisions decide(Map<String, byte[]> classes, List<ConfigPlugins.Config> configs, String plugin, Set<String> coreMods, LegacyModSet mods, boolean client) {
        List<String> loaders = new ArrayList<>();
        for (var e : classes.entrySet()) {
            if (!e.getKey().startsWith(API) && has(e.getValue(), LOADER)) loaders.add(late(e.getValue()));
        }
        loaders.removeIf(String::isEmpty);
        byte[] core = plugin == null || plugin.isBlank() ? null : classes.get(plugin.trim().replace('.', '/') + ".class");
        boolean early = core != null && has(core, EARLY);
        if (loaders.isEmpty() && !early && configs.isEmpty()) return MixinQueue.Decisions.NONE;
        configs.sort(java.util.Comparator.comparing(ConfigPlugins.Config::name));
        Map<String, Set<String>> refused = new TreeMap<>();
        Set<String> registered = java.util.Collections.synchronizedSet(new TreeSet<>());
        java.util.Collections.sort(loaders);
        Map<String, Set<String>> listed = new TreeMap<>();
        List<String> notes = new ArrayList<>();
        synchronized (LateMixinLists1710.class) {
            Own own = new Own(classes);
            String[] phase = {"DEFAULT"};
            asked = new Asked(mods, own, client, registered, phase);
            try {
                if (core != null) {
                    Object[] answer = new Object[2];
                    Throwable failed = plugin(plugin.trim(), own, coreMods, answer);
                    if (answer[0] instanceof String config && answer[1] instanceof List<?> l) {
                        Set<String> names = listed.computeIfAbsent(config, k -> new TreeSet<>());
                        for (Object o : l) if (o instanceof String s) names.add(s);
                    } else if (early) {
                        notes.add("The coremod " + plugin.trim() + " could not be asked which mixins apply (" + (failed == null ? "it names none" : reason(failed))
                                + "); its mixins on Minecraft's own classes are not applied to the layer's classes");
                    }
                }
                for (String loader : loaders) {
                    String name = loader.replace('/', '.');
                    Object[] answer = new Object[2];
                    Throwable failed = run(own, () -> {
                        Late late = (Late) instance(Class.forName(name, true, own));
                        answer[0] = late.getMixinConfig();
                        answer[1] = late.getMixins(new Ids(mods));
                    });
                    if (failed != null || !(answer[0] instanceof String config)) {
                        notes.add("The mod's late mixin loader " + name + " could not be asked which mixins apply (" + (failed == null ? "it names no config" : reason(failed))
                                + "); its mixins on other mods' classes are not applied");
                        continue;
                    }
                    Set<String> names = listed.computeIfAbsent(config, k -> new TreeSet<>());
                    if (answer[1] instanceof List<?> l) for (Object o : l) if (o instanceof String s) names.add(s);
                }
                for (ConfigPlugins.Config config : configs) {
                    phase[0] = config.phase();
                    Object[] answer = new Object[1];
                    Throwable failed = run(own, () -> {
                        if (!(instance(Class.forName(config.plugin(), true, own)) instanceof MixinQueue.Plugin p)) throw new ClassCastException(config.plugin() + " is no config plugin");
                        answer[0] = ConfigPlugins.ask(config, p, classes);
                    });
                    if (failed != null || !(answer[0] instanceof ConfigPlugins.Answer a)) {
                        notes.add("Mixin config " + config.name() + ": its plugin " + config.plugin() + " could not be asked which mixins apply (" + (failed == null ? "no answer" : reason(failed))
                                + "); those on other mods' classes apply where their target fits, those on Minecraft's own classes do not");
                        continue;
                    }
                    listed.computeIfAbsent(config.name(), k -> new TreeSet<>()).addAll(a.wanted());
                    if (!a.refused().isEmpty()) refused.put(config.name(), a.refused());
                }
            } finally {
                asked = null;
            }
        }
        return new MixinQueue.Decisions(Set.of(), refused, notes, listed, new TreeSet<>(registered));
    }

    /** The coremod plugin's constructor and its own (early) list, which the library asked for before the late ones. */
    private static Throwable plugin(String plugin, Own own, Set<String> coreMods, Object[] answer) {
        return run(own, () -> {
            Object p = instance(Class.forName(plugin, true, own));
            if (!(p instanceof Early early)) return;
            answer[0] = early.getMixinConfig();
            answer[1] = early.getMixins(new LinkedHashSet<>(coreMods));
        });
    }

    private static Object instance(Class<?> type) throws ReflectiveOperationException {
        var constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        return constructor.newInstance();
    }

    private interface Question {
        void ask() throws Throwable;
    }

    private static Throwable run(ClassLoader context, Question question) {
        Throwable[] failed = new Throwable[1];
        Thread t = new Thread(() -> {
            try {
                question.ask();
            } catch (Throwable e) {
                failed[0] = e;
            }
        }, "legacyconnector-late-mixins");
        t.setDaemon(true);
        t.setContextClassLoader(context);
        t.start();
        try {
            t.join(LIMIT_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return t.isAlive() ? new java.util.concurrent.TimeoutException("no answer in " + LIMIT_MILLIS / 1000 + " s") : failed[0];
    }

    private static String reason(Throwable t) {
        while (t.getCause() != null && t.getCause() != t && (t instanceof java.lang.reflect.InvocationTargetException || t instanceof ExceptionInInitializerError)) t = t.getCause();
        return t.toString();
    }

    /** The ids of the installed mods; asked for one, it also knows the ids the layer satisfies in another way. */
    private static final class Ids extends AbstractSet<String> {
        private final LegacyModSet mods;
        private final Set<String> ids;

        Ids(LegacyModSet mods) {
            this.mods = mods;
            this.ids = new TreeSet<>(mods.ids());
            ids.addAll(BUILT_IN);
        }

        @Override
        public boolean contains(Object id) {
            return id instanceof String s && installed(mods, s);
        }

        @Override
        public boolean containsAll(java.util.Collection<?> all) {
            for (Object o : all) if (!contains(o)) return false;
            return true;
        }

        @Override
        public Iterator<String> iterator() {
            return ids.iterator();
        }

        @Override
        public int size() {
            return ids.size();
        }
    }

    /** The jar's classes, and those of other jars that use the library's API, with the stand-ins; everything else comes from the coremods' loader. */
    private final class Own extends ClassLoader {
        private final Map<String, byte[]> files;

        Own(Map<String, byte[]> files) {
            super("legacyconnector-late-mixins", coremods);
            this.files = files;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> known = findLoadedClass(name);
                if (known != null) return known;
                String path = name.replace('.', '/');
                if (path.startsWith(SELF) || path.startsWith("org/kylebeep/legacyconnector/loader/transform/MixinQueue$")) return Class.forName(name, false, LateMixinLists1710.class.getClassLoader());
                byte[] bytes = files.get(path + ".class");
                if (bytes == null) {
                    byte[] other = path.startsWith("java/") || path.startsWith("net/minecraft") || path.startsWith(FML) || path.startsWith("org/") ? null : find(path);
                    if (other == null || !has(other, API) && !has(other, PLUGIN)) return super.loadClass(name, resolve);
                    bytes = other;
                }
                byte[] b = standIns(prepare.apply(name, registrations(bytes)));
                return defineClass(name, b, 0, b.length);
            }
        }

        /** The class file of a class of the set, or null. */
        byte[] find(String path) {
            byte[] own = files.get(path + ".class");
            if (own != null) return own;
            try (InputStream in = coremods.getResourceAsStream(path + ".class")) {
                return in == null ? null : in.readAllBytes();
            } catch (IOException e) {
                return null;
            }
        }
    }

    /** The configs a coremod registers by itself: taken here before {@link CoremodMixinBootstrap} empties the calls, as it does for the coremods that really run. */
    private static byte[] registrations(byte[] bytes) {
        String mixins = "org/spongepowered/asm/mixin/Mixins";
        if (!has(bytes, mixins)) return bytes;
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new org.objectweb.asm.ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, desc, signature, exceptions)) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String method, String d, boolean itf) {
                        boolean here = owner.equals(mixins) && Set.of("addConfiguration(Ljava/lang/String;)V", "addConfigurations([Ljava/lang/String;)V").contains(method + d);
                        super.visitMethodInsn(opcode, here ? SELF + "$Configs" : owner, method, d, itf);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }

    private static byte[] standIns(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassRemapper(writer, new Remapper() {
            @Override
            public String map(String name) {
                String to = STAND_INS.get(name);
                if (to != null) return to;
                return name.startsWith("org/spongepowered/asm/lib/") ? "org/objectweb/asm/" + name.substring("org/spongepowered/asm/lib/".length()) : name;
            }
        }) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, desc, signature, exceptions)) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String method, String d, boolean itf) {
                        if (owner.equals(FML + "common/Loader") && method.equals("isModLoaded") && d.equals("(Ljava/lang/String;)Z")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "present", d, false);
                        } else if (owner.equals(FML + "common/FMLCommonHandler") && (method.equals("getSide") || method.equals("getEffectiveSide"))) {
                            super.visitInsn(Opcodes.POP);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, FML + "relauncher/FMLLaunchHandler", "side", d, false);
                        } else if (owner.equals("java/lang/Class") && method.equals("getClassLoader")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "loader", "(Ljava/lang/Class;)Ljava/lang/ClassLoader;", false);
                        } else {
                            super.visitMethodInsn(opcode, owner, method, d, itf);
                        }
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }

    /** The containers FML 1.7.10 lists beside the mods ({@code Loader.identifyMods}), as they write their ids; Minecraft's own is not among them. */
    private static final Set<String> BUILT_IN = Set.of("mcp", "FML", "Forge");

    private static boolean installed(LegacyModSet mods, String id) {
        if (BUILT_IN.contains(id)) return true;
        for (String own : List.of("Minecraft", "mcp", "FML", "Forge")) if (own.equalsIgnoreCase(id)) return false; // ids are told apart by case
        return mods.present(id);
    }

    /**
     * {@code Class.getClassLoader} of the classes asked here: LaunchWrapper's loader, as the original had. Campfire Backport casts its own to that while it looks for
     * the mods its mixins change, and took a failed cast for "not there".
     */
    public static ClassLoader loader(Class<?> type) {
        ClassLoader l = type.getClassLoader();
        return l instanceof Own own ? own.getParent() : l;
    }

    /** {@code Loader.isModLoaded} of the classes asked here. */
    public static boolean present(String id) {
        Asked a = asked;
        return a != null && installed(a.mods, id);
    }

    private static boolean client() {
        Asked a = asked;
        return a == null || a.client;
    }

    // ---- the library's API, under its own rules ----

    public interface Late {
        String getMixinConfig();

        List<String> getMixins(Set<String> loadedMods);
    }

    public interface Early {
        String getMixinConfig();

        List<String> getMixins(Set<String> loadedCoreMods);
    }

    public enum Phase { EARLY, LATE }

    public enum Side { COMMON, CLIENT, SERVER }

    public interface Base {}

    public interface Mixins extends Base {
        MixinBuilder getBuilder();

        static <E extends Enum<E> & Mixins> List<String> getMixins(Class<E> catalogue) {
            return select(catalogue, null, Set.of(), Set.of());
        }

        static <E extends Enum<E> & Mixins> List<String> getEarlyMixins(Class<E> catalogue, Set<String> loadedCoreMods) {
            return select(catalogue, Phase.EARLY, loadedCoreMods, Set.of());
        }

        static <E extends Enum<E> & Mixins> List<String> getLateMixins(Class<E> catalogue, Set<String> loadedMods) {
            return select(catalogue, Phase.LATE, Set.of(), loadedMods);
        }

        private static <E extends Enum<E> & Mixins> List<String> select(Class<E> catalogue, Phase phase, Set<String> coreMods, Set<String> mods) {
            List<String> out = new ArrayList<>();
            for (E e : catalogue.getEnumConstants()) {
                MixinBuilder b = e.getBuilder();
                if (b == null) throw new NullPointerException("Builder is null for IMixins : " + e.name());
                if (phase != null && b.phase == null) throw new IllegalArgumentException("No Phase specified for IMixins : " + e.name());
                if (b.phase == phase && b.applyIf.get() && b.fits(coreMods, mods)) b.addTo(out);
            }
            return out;
        }
    }

    public interface Transformers extends Base {
        TransformerBuilder getBuilder();

        static <E extends Enum<E> & Transformers> String[] getTransformers(Class<E> catalogue) {
            return new String[0]; // the coremods' own run answers this one
        }
    }

    public abstract static class Builder {
        protected List<String> commonClasses = new ArrayList<>(), clientClasses = new ArrayList<>(), serverClasses = new ArrayList<>();
        protected List<Target> requiredMods = new ArrayList<>(), excludedMods = new ArrayList<>();
        protected Phase phase;
        protected Supplier<Boolean> applyIf = () -> true;

        protected Builder setApplyIf(Supplier<Boolean> condition) {
            applyIf = condition;
            return this;
        }

        protected Builder addRequiredMod(Target mod) {
            requiredMods.add(mod);
            return this;
        }

        protected Builder addExcludedMod(Target mod) {
            excludedMods.add(mod);
            return this;
        }

        void add(Side side, String... names) {
            (side == Side.CLIENT ? clientClasses : side == Side.SERVER ? serverClasses : commonClasses).addAll(Arrays.asList(names));
        }

        boolean fits(Set<String> coreMods, Set<String> mods) {
            for (Target t : requiredMods) if (!t.getBuilder().isTargetPresent(coreMods, mods)) return false;
            for (Target t : excludedMods) if (t.getBuilder().isTargetPresent(coreMods, mods)) return false;
            return true;
        }

        void addTo(List<String> out) {
            out.addAll(commonClasses);
            out.addAll(client() ? clientClasses : serverClasses);
        }
    }

    public static class MixinBuilder extends Builder {
        public MixinBuilder() {}

        public MixinBuilder(String description) {}

        public MixinBuilder addCommonMixins(String... names) {
            add(Side.COMMON, names);
            return this;
        }

        public MixinBuilder addClientMixins(String... names) {
            add(Side.CLIENT, names);
            return this;
        }

        public MixinBuilder addServerMixins(String... names) {
            add(Side.SERVER, names);
            return this;
        }

        public MixinBuilder addSidedMixins(Side side, String... names) {
            add(side, names);
            return this;
        }

        @Override
        public MixinBuilder setApplyIf(Supplier<Boolean> condition) {
            super.setApplyIf(condition);
            return this;
        }

        @Override
        public MixinBuilder addRequiredMod(Target mod) {
            super.addRequiredMod(mod);
            return this;
        }

        @Override
        public MixinBuilder addExcludedMod(Target mod) {
            super.addExcludedMod(mod);
            return this;
        }

        public MixinBuilder setPhase(Phase of) {
            phase = of;
            return this;
        }
    }

    public static class TransformerBuilder extends Builder {
        public TransformerBuilder() {}

        public TransformerBuilder(String description) {}

        public TransformerBuilder addCommonTransformers(String... names) {
            return this;
        }

        public TransformerBuilder addClientTransformers(String... names) {
            return this;
        }

        public TransformerBuilder addServerTransformers(String... names) {
            return this;
        }

        public TransformerBuilder addSidedTransformers(Side side, String... names) {
            return this;
        }

        @Override
        public TransformerBuilder setApplyIf(Supplier<Boolean> condition) {
            return this;
        }

        @Override
        public TransformerBuilder addRequiredMod(Target mod) {
            return this;
        }

        @Override
        public TransformerBuilder addExcludedMod(Target mod) {
            return this;
        }
    }

    public interface Target {
        TargetBuilder getBuilder();
    }

    public static class TargetBuilder implements Target {
        private String coreModClass, modId, targetClass;
        private Predicate<ClassNode> test;

        public TargetBuilder() {}

        public TargetBuilder setCoreModClass(String name) {
            coreModClass = name;
            return this;
        }

        public TargetBuilder setModId(String id) {
            modId = id;
            return this;
        }

        public TargetBuilder setTargetClass(String name) {
            targetClass = name;
            return this;
        }

        public TargetBuilder setClassNodeTest(Predicate<ClassNode> of) {
            test = of;
            return this;
        }

        public TargetBuilder testModID(String id) {
            return testModAnnotation(id::equals, null, null);
        }

        public TargetBuilder testModVersion(String id, String version) {
            return testModAnnotation(id::equals, null, version::equals);
        }

        public TargetBuilder testModVersion(String id, Predicate<String> version) {
            return testModAnnotation(id::equals, null, version);
        }

        public TargetBuilder testModAnnotation(Predicate<String> id, Predicate<String> name, Predicate<String> version) {
            test = Predicates.testModAnnotation(id, name, version);
            return this;
        }

        @Override
        public TargetBuilder getBuilder() {
            return this;
        }

        protected boolean isTargetPresent(Set<String> coreMods, Set<String> mods) {
            if (coreModClass != null && coreMods.contains(coreModClass) || modId != null && mods.contains(modId)) return true;
            Asked a = asked;
            byte[] bytes = targetClass == null || a == null ? null : a.classes.find(targetClass.replace('.', '/'));
            if (bytes == null) return false;
            if (test == null) return true;
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            return test.test(node);
        }
    }

    public static class Predicates {
        public static Predicate<String> equals(String s) {
            return s::equals;
        }

        public static Predicate<String> contains(String s) {
            return v -> v.contains(s);
        }

        public static Predicate<String> endsWith(String s) {
            return v -> v.endsWith(s);
        }

        public static Predicate<String> startsWith(String s) {
            return v -> v.startsWith(s);
        }

        public static Predicate<String> matches(String regex) {
            return v -> v.matches(regex);
        }

        public static Predicate<String> versionGreater(String than) {
            return v -> new DefaultArtifactVersion(v).compareTo(new DefaultArtifactVersion(than)) > 0;
        }

        public static Predicate<String> versionLower(String than) {
            return v -> new DefaultArtifactVersion(v).compareTo(new DefaultArtifactVersion(than)) < 0;
        }

        /** Every given test holds for its value of the class's {@code @Mod} annotation (a value that is not there is empty). */
        public static Predicate<ClassNode> testModAnnotation(Predicate<String> id, Predicate<String> name, Predicate<String> version) {
            if (id == null && name == null && version == null) throw new IllegalArgumentException("At least one of the Mod Annotation test predicates must be non null");
            return node -> {
                if (node.visibleAnnotations != null) for (AnnotationNode a : node.visibleAnnotations) {
                    if (!a.desc.equals("L" + FML + "common/Mod;") || a.values == null) continue;
                    Map<String, String> values = new HashMap<>();
                    for (int i = 0; i + 1 < a.values.size(); i += 2) if (a.values.get(i + 1) instanceof String s) values.put((String) a.values.get(i), s);
                    return (id == null || id.test(values.getOrDefault("modid", ""))) && (name == null || name.test(values.getOrDefault("name", "")))
                            && (version == null || version.test(values.getOrDefault("version", "")));
                }
                return false;
            };
        }
    }

    public static class Environment {
        private static final Environment CURRENT = new Environment();

        public static Environment getCurrentEnvironment() {
            return CURRENT;
        }

        public static Environment getDefaultEnvironment() {
            return CURRENT;
        }

        public EnvironmentSide getSide() {
            return client() ? EnvironmentSide.CLIENT : EnvironmentSide.SERVER;
        }

        public EnvironmentPhase getPhase() {
            Asked a = asked;
            return EnvironmentPhase.of(a == null ? "DEFAULT" : a.phase[0]);
        }

        public Environment setSide(EnvironmentSide side) {
            return this;
        }

        public Environment addConfiguration(String config) {
            Configs.addConfiguration(config);
            return this;
        }
    }

    /** The phase a config is chosen in: the one it names, else the last. */
    public static final class EnvironmentPhase {
        public static final EnvironmentPhase PREINIT = new EnvironmentPhase("PREINIT"), INIT = new EnvironmentPhase("INIT"), DEFAULT = new EnvironmentPhase("DEFAULT");
        private final String name;

        private EnvironmentPhase(String name) {
            this.name = name;
        }

        static EnvironmentPhase of(String name) {
            return name.equals("PREINIT") ? PREINIT : name.equals("INIT") ? INIT : DEFAULT;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    /** Takes the configs a coremod registers while it is made: under a condition of its own or not, here they are. */
    public static final class Configs {
        private Configs() {}

        public static void addConfiguration(String config) {
            Asked a = asked;
            if (a != null && config != null) a.registered.add(config);
        }

        public static void addConfigurations(String... configs) {
            for (String c : configs) addConfiguration(c);
        }
    }

    /** Mixin libraries let a plugin put another mod's jar on the class path before its mixins; here the whole set is known from the start. */
    public static final class ClassPath {
        private ClassPath() {}

        public static void addJar(java.io.File jar) {}
    }

    /** Mixin is there already. */
    public static final class Bootstrap {
        private Bootstrap() {}

        public static void init() {}
    }

    public enum EnvironmentSide { UNKNOWN, CLIENT, SERVER }
}
