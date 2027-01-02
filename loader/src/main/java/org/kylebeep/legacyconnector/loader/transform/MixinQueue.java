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
 * extends the booter's or asks the booter's registry (made for a version range of another mod, for instance). MixinBooter's early and late mixin loaders
 * ({@code getMixinConfigs}, {@code shouldMixinConfigQueue}) and {@code Mixins.addConfiguration} behind {@code Loader.isModLoaded} are asked the same way.
 * Without the answers every mixin applied whose target exists, also those for other versions of the target mod, and those written for a mod that is not
 * installed whose targets are in a mod that is (#942). The raw classes run in a loader of their own over the coremods' one; Mixin itself is not
 * there, so the few parts of it such a plugin uses are stand-ins. No answer (any failure) leaves a mixin as before: applied when its target fits.
 */
public final class MixinQueue {
    private static final String API = "fermiumbooter/FermiumRegistryAPI";
    static final String BOOTER_PLUGIN = "fermiumbooter/FermiumMixinPlugin";
    private static final String SCANNER = "fermiumbooter/util/FermiumJarScanner";
    private static final String CONFIG_DESC = "Lfermiumbooter/annotations/MixinConfig;";
    private static final String MIXIN_DESC = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String BOOTER = "zone/rong/mixinbooter/";
    static final String LATE_LOADER = BOOTER + "ILateMixinLoader";
    static final String EARLY_LOADER = BOOTER + "IEarlyMixinLoader";
    private static final String MIXINS = "org/spongepowered/asm/mixin/Mixins";
    private static final String FML_LOADER = "net/minecraftforge/fml/common/Loader";
    private static final String SELF = "org/kylebeep/legacyconnector/loader/transform/MixinQueue";
    /** Coremod plugins whose only work is to start Mixin and queue configs: the translation does both, and theirs would unpack a Mixin of its own. */
    private static final Set<String> BOOTERS = Set.of("fermiumbooter.FermiumLoadingPlugin");
    private static final Map<String, String> STAND_INS = Map.ofEntries(
            Map.entry(LATE_LOADER, SELF + "$ConfigLoader"),
            Map.entry(EARLY_LOADER, SELF + "$ConfigLoader"),
            Map.entry(BOOTER + "Context", SELF + "$Context"),
            Map.entry(BOOTER + "Context$ModLoader", SELF + "$ModLoader"),
            Map.entry("org/spongepowered/asm/mixin/injection/InjectionPoint", SELF + "$Point"),
            Map.entry("org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin", SELF + "$Plugin"),
            Map.entry(BOOTER_PLUGIN, SELF + "$BooterPlugin"),
            Map.entry("org/spongepowered/asm/service/MixinService", SELF + "$Service"),
            Map.entry("org/spongepowered/asm/service/IMixinService", SELF + "$Service"),
            Map.entry("org/spongepowered/asm/service/IClassBytecodeProvider", SELF + "$Service"));

    /**
     * {@code off}: configs whose conditions do not hold; {@code refused}: config to the mixins (as the config lists them) its plugin does not apply;
     * {@code listed}: config to the mixins the mod's code adds to it ({@link LateMixinLists1710}).
     */
    public record Decisions(Set<String> off, Map<String, Set<String>> refused, List<String> notes, Map<String, Set<String>> listed) {
        static final Decisions NONE = new Decisions(Set.of(), Map.of(), List.of());

        Decisions(Set<String> off, Map<String, Set<String>> refused, List<String> notes) {
            this(off, refused, notes, Map.of());
        }
    }

    /** What the coremods' answers are about at the moment; one jar is asked at a time. */
    private record Asked(LegacyModSet mods, Map<String, byte[]> classes, boolean[] unsure) {
        Asked(LegacyModSet mods, Map<String, byte[]> classes) {
            this(mods, classes, new boolean[1]);
        }
    }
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
                boolean manifest = name.equals(java.util.jar.JarFile.MANIFEST_NAME);
                if (!manifest && !name.endsWith(".class") && (!name.endsWith(".json") || name.startsWith("assets/") || name.startsWith("data/") || name.startsWith("META-INF/"))) continue;
                if (name.startsWith("fermiumbooter/")) return Map.of();
                byte[] bytes;
                try (InputStream in = zip.getInputStream(e)) {
                    bytes = in.readAllBytes();
                }
                asks |= name.endsWith(".class") && (has(bytes, API) || has(bytes, BOOTER_PLUGIN) || !name.startsWith(BOOTER) && listsConfigs(bytes));
                out.put(name, bytes);
            }
        }
        return asks ? out : Map.of();
    }

    /** Whether the class is a mixin loader of MixinBooter or registers configs with Mixin itself. */
    static boolean listsConfigs(byte[] bytes) {
        return has(bytes, LATE_LOADER) || has(bytes, EARLY_LOADER) || has(bytes, MIXINS) && has(bytes, "addConfiguration");
    }

    private static boolean has(byte[] bytes, String text) {
        return new String(bytes, StandardCharsets.ISO_8859_1).contains(text);
    }

    /** Whether the jar has code that decides about its mixin configs; a jar without a mixin config at its top is not read. */
    static boolean asks(Path jar) {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            if (zip.stream().noneMatch(e -> e.getName().indexOf('/') < 0 && e.getName().endsWith(".json") && e.getName().contains("mixin"))) return false;
            return !classesOf(jar).isEmpty();
        } catch (IOException | RuntimeException e) {
            return false; // reported where the jar is read for its translation
        }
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
                off.addAll(notListed(files, off, notes));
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

    /**
     * The jar's configs that the mod's own code does not queue in this mod set: a mixin loader leaves them out of {@code getMixinConfigs}, its
     * {@code shouldMixinConfigQueue} says no, or the only {@code Mixins.addConfiguration} for one is behind a {@code Loader.isModLoaded} that does
     * not hold. Only a config the asked code names can be left out; one the manifest names, or that any loader or call does queue, stays, and so does
     * everything a loader that cannot be asked names.
     */
    private Set<String> notListed(Map<String, byte[]> files, Set<String> alreadyOff, List<String> notes) {
        Map<String, ClassNode> nodes = new TreeMap<>();
        for (var e : files.entrySet()) {
            if (!e.getKey().endsWith(".class") || e.getKey().startsWith(BOOTER) || e.getKey().startsWith("META-INF/") || e.getKey().endsWith("module-info.class")) continue;
            ClassNode node = new ClassNode();
            try {
                new ClassReader(e.getValue()).accept(node, 0);
            } catch (RuntimeException ex) {
                continue; // reported where the jar is translated
            }
            nodes.put(node.name, node);
        }
        Set<String> queued = new TreeSet<>(), not = new TreeSet<>(), keep = new TreeSet<>();
        byte[] manifest = files.get(java.util.jar.JarFile.MANIFEST_NAME);
        if (manifest != null) {
            try {
                String configs = new java.util.jar.Manifest(new java.io.ByteArrayInputStream(manifest)).getMainAttributes().getValue("MixinConfigs");
                if (configs != null) for (String c : configs.split(",")) keep.add(c.trim());
            } catch (IOException ignored) {
                // an unreadable manifest names nothing
            }
        }
        for (ClassNode node : nodes.values()) registered(node, queued, not);
        Own own = null;
        for (ClassNode node : nodes.values()) {
            if ((node.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE)) != 0 || !isConfigLoader(node, nodes)) continue;
            if (own == null) own = new Own(files, true);
            Set<String> named = named(node, nodes);
            List<String> listed = new ArrayList<>();
            Set<String> accepted = new TreeSet<>();
            Own loader = own;
            String name = node.name.replace('/', '.');
            Asked a = asked;
            a.unsure()[0] = false;
            Throwable failed = LateMixinLists1710.run(loader, () -> {
                var constructor = Class.forName(name, true, loader).getDeclaredConstructor();
                constructor.setAccessible(true);
                ConfigLoader instance = (ConfigLoader) constructor.newInstance();
                List<String> configs = instance.getMixinConfigs();
                if (configs == null) return;
                for (Object o : configs) {
                    if (!(o instanceof String config)) continue;
                    listed.add(config);
                    if (instance.shouldMixinConfigQueue(new Context(config))) accepted.add(config);
                }
            });
            if (failed != null || a.unsure()[0]) {
                notes.add("The mixin loader " + name + " could not be asked which configs it queues ("
                        + (failed != null ? LateMixinLists1710.reason(failed) : "it reads the other mods' containers") + "); its configs are applied where their targets fit");
                keep.addAll(named);
                continue;
            }
            queued.addAll(accepted);
            for (String c : listed) if (!accepted.contains(c)) not.add(c);
            for (String c : named) if (!listed.contains(c)) not.add(c);
        }
        not.removeAll(queued);
        not.removeAll(keep);
        not.removeIf(c -> !c.endsWith(".json") || !files.containsKey(c) || alreadyOff.contains(c));
        if (!not.isEmpty()) notes.add("The mod's own code does not queue " + String.join(", ", not) + " with these mods");
        return not;
    }

    private static boolean isConfigLoader(ClassNode node, Map<String, ClassNode> nodes) {
        if (node == null) return false;
        for (String i : node.interfaces) if (i.equals(LATE_LOADER) || i.equals(EARLY_LOADER) || isConfigLoader(nodes.get(i), nodes)) return true;
        return isConfigLoader(nodes.get(node.superName), nodes);
    }

    /** The config names the code of a loader (its superclasses in the jar and its nested classes) holds. */
    private static Set<String> named(ClassNode loader, Map<String, ClassNode> nodes) {
        Set<String> out = new TreeSet<>();
        for (ClassNode c = loader; c != null; c = nodes.get(c.superName)) {
            for (ClassNode n : nodes.values()) {
                if (!n.name.equals(c.name) && !n.name.startsWith(c.name + "$")) continue;
                for (MethodNode m : n.methods) {
                    for (var in : m.instructions) {
                        if (in instanceof org.objectweb.asm.tree.LdcInsnNode ldc && ldc.cst instanceof String s && s.endsWith(".json")) out.add(s);
                    }
                }
            }
        }
        return out;
    }

    /**
     * The configs the class registers with {@code Mixins.addConfiguration("name")}: into {@code queued} when the call can run, into {@code not} when
     * every way to it goes through a {@code Loader.isModLoaded("id")} that says otherwise.
     */
    private static void registered(ClassNode node, Set<String> queued, Set<String> not) {
        for (MethodNode m : node.methods) {
            var code = m.instructions;
            boolean adds = false;
            for (var in : code) adds |= in instanceof MethodInsnNode c && c.owner.equals(MIXINS) && c.name.equals("addConfiguration");
            if (!adds) continue;
            boolean[] runs = new boolean[code.size()];
            java.util.ArrayDeque<org.objectweb.asm.tree.AbstractInsnNode> next = new java.util.ArrayDeque<>();
            next.add(code.getFirst());
            for (var t : m.tryCatchBlocks) next.add(t.handler);
            while (!next.isEmpty()) {
                var in = next.pop();
                int at = code.indexOf(in);
                if (runs[at]) continue;
                runs[at] = true;
                int op = in.getOpcode();
                if (in instanceof org.objectweb.asm.tree.JumpInsnNode jump) {
                    Boolean loaded = op == Opcodes.IFEQ || op == Opcodes.IFNE ? loadedBefore(in) : null;
                    // IFEQ jumps when the answer is false, IFNE when it is true
                    Boolean jumps = loaded == null ? null : loaded == (op == Opcodes.IFNE);
                    if (jumps == null || jumps) next.add(jump.label);
                    if (op != Opcodes.GOTO && (jumps == null || !jumps) && in.getNext() != null) next.add(in.getNext());
                } else if (in instanceof org.objectweb.asm.tree.TableSwitchInsnNode s) {
                    next.add(s.dflt);
                    next.addAll(s.labels);
                } else if (in instanceof org.objectweb.asm.tree.LookupSwitchInsnNode s) {
                    next.add(s.dflt);
                    next.addAll(s.labels);
                } else if (op != Opcodes.ATHROW && (op < Opcodes.IRETURN || op > Opcodes.RETURN) && in.getNext() != null) {
                    next.add(in.getNext());
                }
            }
            for (var in : code) {
                if (in instanceof MethodInsnNode c && c.owner.equals(MIXINS) && c.name.equals("addConfiguration")
                        && real(c.getPrevious()) instanceof org.objectweb.asm.tree.LdcInsnNode ldc && ldc.cst instanceof String config) {
                    (runs[code.indexOf(in)] ? queued : not).add(config);
                }
            }
        }
    }

    /** The answer of {@code Loader.isModLoaded("id")} a branch tests, or null when it tests something else. */
    private static Boolean loadedBefore(org.objectweb.asm.tree.AbstractInsnNode branch) {
        if (real(branch.getPrevious()) instanceof MethodInsnNode c && c.owner.equals(FML_LOADER) && c.name.equals("isModLoaded")
                && real(c.getPrevious()) instanceof org.objectweb.asm.tree.LdcInsnNode ldc && ldc.cst instanceof String id) {
            return mods().present(id);
        }
        return null;
    }

    private static org.objectweb.asm.tree.AbstractInsnNode real(org.objectweb.asm.tree.AbstractInsnNode in) {
        while (in != null && in.getOpcode() < 0) in = in.getPrevious();
        return in;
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

        /** Every class of the jar, not only those that name Mixin: a mixin loader's answer can come from any of them. */
        private final boolean all;

        Own(Map<String, byte[]> files) {
            this(files, false);
        }

        Own(Map<String, byte[]> files, boolean all) {
            super("legacyconnector-mixin-queue", coremods);
            this.files = files;
            this.all = all;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> known = findLoadedClass(name);
                if (known != null) return known;
                if (name.startsWith("org.kylebeep.legacyconnector.loader.transform.MixinQueue")) return Class.forName(name, false, MixinQueue.class.getClassLoader());
                byte[] bytes = files.get(name.replace('.', '/') + ".class");
                if (bytes == null || name.startsWith("zone.rong.mixinbooter.")
                        || !all && !has(bytes, "org/spongepowered/asm/") && !has(bytes, BOOTER_PLUGIN) && !has(bytes, CONFIG_DESC)) return super.loadClass(name, resolve);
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
                        if (owner.equals(FML_LOADER) && method.equals("isModLoaded") && d.equals("(Ljava/lang/String;)Z")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "present", d, false);
                            return;
                        }
                        // what the mixin loaders may read of the mod list (the coremods' loader has none)
                        if (owner.equals(FML_LOADER) && (method.equals("getIndexedModList") || method.equals("getModList") || method.equals("getActiveModList"))) {
                            super.visitInsn(Opcodes.POP);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, method, d, false);
                            return;
                        }
                        // the service and its bytecode provider are interfaces there and one interface here; the holder with the static getter is a class
                        super.visitMethodInsn(opcode, owner, method, d, itf || owner.equals("org/spongepowered/asm/service/MixinService"));
                    }

                    @Override
                    public void visitInvokeDynamicInsn(String n, String d, org.objectweb.asm.Handle bsm, Object... args) {
                        Object[] out = args.clone();
                        for (int i = 0; i < out.length; i++) {
                            if (out[i] instanceof org.objectweb.asm.Handle h && h.getOwner().equals(FML_LOADER) && h.getName().equals("isModLoaded")) {
                                out[i] = new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, SELF, "present", h.getDesc(), false);
                            }
                        }
                        super.visitInvokeDynamicInsn(n, d, bsm, out);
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

    /** {@code Loader.getIndexedModList()} of the classes asked: the ids are answered; a container of an installed mod is not at hand. */
    public static Map<String, Object> getIndexedModList() {
        return new java.util.AbstractMap<>() {
            @Override
            public boolean containsKey(Object id) {
                return id instanceof String s && mods().present(s);
            }

            @Override
            public Object get(Object id) {
                if (containsKey(id)) unsure();
                return null;
            }

            @Override
            public Set<Map.Entry<String, Object>> entrySet() {
                unsure();
                return Set.of();
            }
        };
    }

    public static List<Object> getModList() {
        unsure();
        return new ArrayList<>();
    }

    public static List<Object> getActiveModList() {
        return getModList();
    }

    private static void unsure() {
        Asked a = asked;
        if (a != null) a.unsure()[0] = true;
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

    /** MixinBooter's early and late mixin loader, as far as they are asked. */
    public interface ConfigLoader {
        List<String> getMixinConfigs();

        default boolean shouldMixinConfigQueue(Context context) {
            return shouldMixinConfigQueue(context.mixinConfig());
        }

        default boolean shouldMixinConfigQueue(String config) {
            return true;
        }

        default void onMixinConfigQueued(Context context) {}

        default void onMixinConfigQueued(String config) {}
    }

    public enum ModLoader { FORGE, CLEANROOM }

    /** What the booter tells a loader about the config it is about to queue. */
    public static final class Context {
        private final String config;

        Context(String config) {
            this.config = config;
        }

        public String mixinConfig() {
            return config;
        }

        public boolean isModPresent(String id) {
            return mods().present(id);
        }

        public ModLoader modLoader() {
            return ModLoader.FORGE;
        }

        public boolean inDev() {
            return false;
        }
    }

    /** An injection point class of a mod, which its loader registers before it answers: there is no Mixin to register it with here. */
    public abstract static class Point {
        public static void register(Class<?> type) {}

        public static void register(Class<?> type, String namespace) {}
    }

    /** Mixin's config plugin, as far as it is asked. */
    public interface Plugin {
        default void onLoad(String mixinPackage) {}

        boolean shouldApplyMixin(String targetClassName, String mixinClassName);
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
