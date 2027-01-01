package org.kylebeep.legacyconnector.loader.transform;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.InsnNode;

/**
 * Asks a 1.12.2 mod's own code which of its mixins apply, where the coremods run (before the translation): the conditions it gives with the configs it queues
 * from its annotated config class ({@code FermiumRegistryAPI.enqueueMixin(name, supplier)}), and its config plugin's {@code shouldApplyMixin} when that plugin
 * extends the booter's or asks the booter's registry (made for a version range of another mod, for instance). Without the answers every mixin applied whose
 * target exists, also those for other versions of the target mod. The raw classes run in a loader of their own over the coremods' one; Mixin itself is not
 * there, so the few parts of it such a plugin uses are stand-ins. No answer (any failure) leaves a mixin as before: applied when its target fits.
 */
public final class MixinQueue {
    private static final String API = "fermiumbooter/FermiumRegistryAPI";
    static final String BOOTER_PLUGIN = "fermiumbooter/FermiumMixinPlugin";
    private static final String SCANNER = "fermiumbooter/util/FermiumJarScanner";
    private static final String CONFIG_DESC = "Lfermiumbooter/annotations/MixinConfig;";
    private static final String MIXIN_DESC = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String SELF = "org/kylebeep/legacyconnector/loader/transform/MixinQueue";
    /** Coremod plugins whose only work is to start Mixin and queue configs: the translation does both, and theirs would unpack a Mixin of its own. */
    private static final Set<String> BOOTERS = Set.of("fermiumbooter.FermiumLoadingPlugin");
    private static final Map<String, String> STAND_INS = Map.of(
            "org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin", SELF + "$Plugin",
            BOOTER_PLUGIN, SELF + "$BooterPlugin",
            "org/spongepowered/asm/service/MixinService", SELF + "$Service",
            "org/spongepowered/asm/service/IMixinService", SELF + "$Service",
            "org/spongepowered/asm/service/IClassBytecodeProvider", SELF + "$Service");

    /**
     * {@code off}: configs whose conditions do not hold; {@code refused}: config to the mixins (as the config lists them) its plugin does not apply;
     * {@code listed}: config to the mixins the mod's code adds to it ({@link LateMixinLists1710}); {@code registered}: the configs the mod's coremod registers itself.
     */
    public record Decisions(Set<String> off, Map<String, Set<String>> refused, List<String> notes, Map<String, Set<String>> listed, Set<String> registered) {
        static final Decisions NONE = new Decisions(Set.of(), Map.of(), List.of());

        Decisions(Set<String> off, Map<String, Set<String>> refused, List<String> notes) {
            this(off, refused, notes, Map.of(), Set.of());
        }
    }

    /** What the coremods' answers are about at the moment; one jar is asked at a time. */
    private record Asked(LegacyModSet mods, Map<String, byte[]> classes) {}
    private static volatile Asked asked;
    private static volatile LegacyModSet loading = LegacyModSet.of(id -> false, List.of(), null);

    private final ClassLoader coremods;
    /** The class loader's own changes of every class it defines, and the coremods' transformers (name, bytes). */
    private final BiFunction<String, byte[], byte[]> prepare;

    MixinQueue(ClassLoader coremods, BiFunction<String, byte[], byte[]> prepare) {
        this.coremods = coremods;
        this.prepare = prepare;
    }

    static boolean booter(String pluginClass) {
        return pluginClass != null && BOOTERS.contains(pluginClass.trim().replace('/', '.'));
    }

    /** The jar's classes and configs when it has anything to ask, otherwise nothing. */
    static Map<String, byte[]> classesOf(Path jar) throws IOException {
        Map<String, byte[]> out = new HashMap<>();
        boolean asks = false;
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                var e = en.nextElement();
                String name = e.getName();
                if (!name.endsWith(".class") && (!name.endsWith(".json") || name.startsWith("assets/") || name.startsWith("data/") || name.startsWith("META-INF/"))) continue;
                if (name.startsWith("fermiumbooter/")) return Map.of();
                byte[] bytes;
                try (InputStream in = zip.getInputStream(e)) {
                    bytes = in.readAllBytes();
                }
                asks |= name.endsWith(".class") && (has(bytes, API) || has(bytes, BOOTER_PLUGIN));
                out.put(name, bytes);
            }
        }
        return asks ? out : Map.of();
    }

    private static boolean has(byte[] bytes, String text) {
        return new String(bytes, StandardCharsets.ISO_8859_1).contains(text);
    }

    public Decisions decide(Path jar, LegacyModSet mods) {
        try {
            Map<String, byte[]> files = classesOf(jar);
            return files.isEmpty() ? Decisions.NONE : decide(files, mods);
        } catch (IOException | RuntimeException e) {
            return new Decisions(Set.of(), Map.of(), List.of("The mod's own mixin conditions could not be read: " + e));
        }
    }

    Decisions decide(Map<String, byte[]> files, LegacyModSet mods) {
        synchronized (MixinQueue.class) {
            asked = new Asked(mods, files);
            Thread thread = Thread.currentThread();
            ClassLoader context = thread.getContextClassLoader();
            thread.setContextClassLoader(coremods);
            try {
                List<String> notes = new ArrayList<>();
                Own own = new Own(files);
                Set<String> off = queued(files, own, notes);
                Map<String, Set<String>> refused = new TreeMap<>();
                for (var e : files.entrySet()) if (e.getKey().endsWith(".json")) refused(e.getKey(), e.getValue(), files, own, refused, notes);
                return new Decisions(off, refused, notes);
            } finally {
                thread.setContextClassLoader(context);
                asked = null;
            }
        }
    }

    /** The configs whose every condition is false, of those the jar's early loaded config classes queue. */
    private Set<String> queued(Map<String, byte[]> files, Own own, List<String> notes) {
        Set<String> off = new TreeSet<>();
        for (var e : files.entrySet()) {
            if (!e.getKey().endsWith(".class") || !has(e.getValue(), API) || !has(e.getValue(), CONFIG_DESC)) continue;
            ClassNode node = new ClassNode();
            new ClassReader(e.getValue()).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
            if (!loadedEarly(node)) continue;
            String holder = node.name.replace('/', '.');
            try {
                Class<?> api = Class.forName(API.replace('/', '.'), true, coremods);
                Map<String, List<Supplier<Boolean>>> early = queue(api, "getEarlyMixins"), late = queue(api, "getLateMixins");
                Map<String, List<Supplier<Boolean>>> earlyBefore = new HashMap<>(early), lateBefore = new HashMap<>(late);
                early.clear();
                late.clear();
                try {
                    Class.forName(holder, true, own);
                    Map<String, List<Supplier<Boolean>>> all = new TreeMap<>();
                    for (var q : List.of(early, late)) q.forEach((config, conditions) -> all.computeIfAbsent(config, k -> new ArrayList<>()).addAll(conditions));
                    for (var c : all.entrySet()) if (!anyHolds(c.getKey(), c.getValue(), holder, notes)) off.add(c.getKey());
                    if (api.getMethod("getRejectMixins").invoke(null) instanceof List<?> rejected) for (Object r : rejected) if (all.containsKey(r)) off.add((String) r);
                } finally {
                    early.putAll(earlyBefore);
                    late.putAll(lateBefore);
                }
            } catch (Throwable t) {
                notes.add("The conditions " + holder + " queues mixin configs with could not be asked (" + reason(t) + "); all of its configs are applied");
            }
        }
        return off;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, List<Supplier<Boolean>>> queue(Class<?> api, String getter) throws ReflectiveOperationException {
        return (Map<String, List<Supplier<Boolean>>>) api.getMethod(getter).invoke(null);
    }

    private static boolean anyHolds(String config, List<Supplier<Boolean>> conditions, String holder, List<String> notes) {
        for (Supplier<Boolean> s : conditions) {
            try {
                if (Boolean.TRUE.equals(s.get())) return true;
            } catch (Throwable t) {
                notes.add("The condition of mixin config " + config + " in " + holder + " failed (" + reason(t) + "); the config is applied");
                return true;
            }
        }
        return false;
    }

    private static boolean loadedEarly(ClassNode node) {
        if (node.visibleAnnotations == null) return false;
        for (AnnotationNode a : node.visibleAnnotations) {
            if (!a.desc.equals(CONFIG_DESC) || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) if ("classloadEarly".equals(a.values.get(i))) return Boolean.TRUE.equals(a.values.get(i + 1));
        }
        return false;
    }

    private void refused(String config, byte[] json, Map<String, byte[]> files, Own own, Map<String, Set<String>> out, List<String> notes) {
        if (json.length > 512 * 1024 || !has(json, "\"package\"") || !has(json, "\"plugin\"")) return;
        JsonObject cfg;
        try {
            JsonElement parsed = JsonParser.parseString(new String(json, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) return;
            cfg = parsed.getAsJsonObject();
        } catch (RuntimeException e) {
            return; // reported where the configs are rewritten
        }
        String pkg = text(cfg, "package"), plugin = text(cfg, "plugin");
        if (pkg == null || plugin == null || !asksBooter(plugin.replace('.', '/'), files)) return;
        Plugin instance;
        try {
            instance = (Plugin) Class.forName(plugin, true, own).getDeclaredConstructor().newInstance();
            instance.onLoad(pkg);
        } catch (Throwable t) {
            notes.add("Mixin config " + config + ": its plugin " + plugin + " could not be asked (" + reason(t) + "); its mixins apply where their target fits");
            return;
        }
        Set<String> no = new TreeSet<>();
        for (String section : new String[] {"mixins", "client", "server"}) {
            if (!(cfg.get(section) instanceof JsonArray list)) continue;
            for (JsonElement m : list) {
                if (!m.isJsonPrimitive()) continue;
                String mixin = pkg + "." + m.getAsString();
                byte[] bytes = files.get(mixin.replace('.', '/') + ".class");
                if (bytes == null) continue;
                try {
                    boolean any = false;
                    List<String> targets = targets(bytes);
                    for (String target : targets) any |= instance.shouldApplyMixin(target, mixin);
                    if (!any && !targets.isEmpty()) no.add(m.getAsString());
                } catch (Throwable t) {
                    notes.add("Mixin config " + config + ": its plugin failed on " + m.getAsString() + " (" + reason(t) + "); the mixin applies where its target fits");
                }
            }
        }
        if (!no.isEmpty()) out.put(config, no);
    }

    private static String text(JsonObject o, String key) {
        return o.get(key) instanceof JsonElement e && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    /** Whether a class of the plugin's chain in the jar extends the booter's plugin or names its registry (directly or in a class of the jar it uses). */
    static boolean asksBooter(String plugin, Map<String, byte[]> files) {
        for (String c = plugin; c != null; ) {
            if (c.equals(BOOTER_PLUGIN)) return true;
            byte[] bytes = files.get(c + ".class");
            if (bytes == null) return false;
            if (has(bytes, API)) return true;
            c = new ClassReader(bytes).getSuperName();
        }
        return false;
    }

    private static List<String> targets(byte[] mixin) {
        ClassNode node = new ClassNode();
        new ClassReader(mixin).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
        List<String> out = new ArrayList<>();
        for (List<AnnotationNode> list : java.util.Arrays.asList(node.invisibleAnnotations, node.visibleAnnotations)) {
            if (list == null) continue;
            for (AnnotationNode a : list) {
                if (!a.desc.equals(MIXIN_DESC) || a.values == null) continue;
                for (Object v : a.values) {
                    if (!(v instanceof List<?> names)) continue;
                    for (Object n : names) out.add(n instanceof Type t ? t.getClassName() : String.valueOf(n).replace('/', '.'));
                }
            }
        }
        return out;
    }

    private static String reason(Throwable t) {
        while (t.getCause() != null && t.getCause() != t && (t instanceof java.lang.reflect.InvocationTargetException || t instanceof ExceptionInInitializerError)) t = t.getCause();
        return t.toString();
    }

    /** The jar's config holders and the classes that name Mixin, with the stand-ins; everything else comes from the coremods' loader. */
    private final class Own extends ClassLoader {
        private final Map<String, byte[]> files;

        Own(Map<String, byte[]> files) {
            super("legacyconnector-mixin-queue", coremods);
            this.files = files;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> known = findLoadedClass(name);
                if (known != null) return known;
                if (name.startsWith("org.kylebeep.legacyconnector.loader.transform.MixinQueue")) return Class.forName(name, false, MixinQueue.class.getClassLoader());
                byte[] bytes = files.get(name.replace('.', '/') + ".class");
                if (bytes == null || !has(bytes, "org/spongepowered/asm/") && !has(bytes, BOOTER_PLUGIN) && !has(bytes, CONFIG_DESC)) return super.loadClass(name, resolve);
                byte[] b = standIns(prepare.apply(name, bytes));
                return defineClass(name, b, 0, b.length);
            }
        }
    }

    private static byte[] standIns(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassRemapper(writer, new SimpleRemapper(STAND_INS)) {
            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                return new org.objectweb.asm.MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, desc, signature, exceptions)) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String method, String d, boolean itf) {
                        // the service and its bytecode provider are interfaces there and one interface here; the holder with the static getter is a class
                        super.visitMethodInsn(opcode, owner, method, d, itf || owner.equals("org/spongepowered/asm/service/MixinService"));
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }

    /**
     * The booter's own jar scanner answers "is this mod there, in which version" from the mods folder as Forge would read it; the layer knows the set it loads
     * (jars in version folders, bridged libraries), so the questions go to it.
     */
    static byte[] answers(byte[] bytes) {
        if (!has(bytes, SCANNER)) return bytes;
        ClassReader reader = new ClassReader(bytes);
        if (!reader.getClassName().equals(SCANNER)) return bytes;
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_STATIC) == 0) continue;
            String to = switch (m.name + m.desc) {
                case "isModPresent(Ljava/lang/String;)Z" -> "present";
                case "isModVersionInRange(Ljava/lang/String;Ljava/lang/String;)Z" -> "inRange";
                case "isModNamed(Ljava/lang/String;Ljava/lang/String;)Z" -> "named";
                case "handleCaching()V" -> "";
                default -> null;
            };
            if (to == null) continue;
            m.instructions.clear();
            m.tryCatchBlocks.clear();
            m.localVariables = null;
            int args = Type.getArgumentTypes(m.desc).length;
            for (int i = 0; i < args; i++) m.instructions.add(new VarInsnNode(Opcodes.ALOAD, i));
            if (to.isEmpty()) {
                m.instructions.add(new InsnNode(Opcodes.RETURN));
            } else {
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, to, m.desc, false));
                m.instructions.add(new InsnNode(Opcodes.IRETURN));
            }
            m.maxStack = m.maxLocals = args;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    // the answers to the booter's questions (called by its classes)

    public static boolean present(String id) {
        return mods().present(id);
    }

    public static boolean inRange(String id, String range) {
        return mods().inRange(id, range);
    }

    public static boolean named(String id, String name) {
        return mods().named(id, name);
    }

    private static LegacyModSet mods() {
        Asked a = asked;
        return a != null ? a.mods : loading;
    }

    /** What a coremod's constructor or injectData is told: the legacy mods the set's jars declare. */
    static void loading(java.util.Collection<org.kylebeep.legacyconnector.loader.LegacyJar> jars, String minecraft) {
        var mods = jars.stream().flatMap(j -> j.mods.stream()).toList();
        Set<String> ids = new java.util.HashSet<>();
        for (var m : mods) if (m.legacyId != null) ids.add(m.legacyId.toLowerCase(java.util.Locale.ROOT));
        loading = LegacyModSet.of(id -> ids.contains(id.toLowerCase(java.util.Locale.ROOT)), mods, minecraft);
    }

    /** Mixin's config plugin, as far as it is asked. */
    public interface Plugin {
        default void onLoad(String mixinPackage) {}

        default String getRefMapperConfig() {
            return null;
        }

        boolean shouldApplyMixin(String targetClassName, String mixinClassName);

        default void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

        default List<String> getMixins() {
            return null;
        }
    }

    /** The booter's config plugin: the toggles and compat handlings on the mixin class. */
    public static class BooterPlugin implements Plugin {
        public static boolean shouldApply(String mixinClassName) {
            Asked a = asked;
            return a == null || MixinToggleConfigs.applies(node(a, mixinClassName), a.mods);
        }

        @Override
        public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
            return shouldApply(mixinClassName);
        }

        public String getRefMapperConfig() {
            return null;
        }

        public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

        public List<String> getMixins() {
            return null;
        }
    }

    /** Mixin's service and its bytecode provider: the classes of the jar being asked. */
    public interface Service {
        Service INSTANCE = new Service() {};

        static Service getService() {
            return INSTANCE;
        }

        default Service getBytecodeProvider() {
            return this;
        }

        default ClassNode getClassNode(String name) throws ClassNotFoundException {
            Asked a = asked;
            if (a == null) throw new ClassNotFoundException(name);
            return node(a, name);
        }

        default ClassNode getClassNode(String name, boolean runTransformers) throws ClassNotFoundException {
            return getClassNode(name);
        }
    }

    private static ClassNode node(Asked a, String name) {
        byte[] bytes = a.classes.get(name.replace('.', '/') + ".class");
        if (bytes == null) throw new IllegalArgumentException("no class " + name + " in the jar");
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }
}
