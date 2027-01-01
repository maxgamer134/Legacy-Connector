package org.kylebeep.legacyconnector.loader.transform;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.McpMappings;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Applies what a legacy coremod added to a Minecraft class (an interface, the fields behind it and their accessors: {@link CoremodHookDiscovery#additions})
 * the way a modern mod would: as a mixin on the shim class. The mixin is generated in legacy names into the jar that owns the added interface, before that
 * jar is translated, so it is relocated and renamed like the mod's own classes; the jar's generated {@code neoforge.mods.toml} registers its config.
 *
 * <p>The added methods keep the transformer's bodies. Their reads and writes of an added field go to the run time's {@code CoremodFields} (over {@code CoremodState}) instead of a field
 * of the shim object: shim views of a game object are not all stable (a chunk view is made per lookup), the state is kept per game object.
 *
 * <p>An annotation a transformer put on the class goes on the mixin; Mixin copies it to the shim class.
 *
 * <p>A class that got added methods but no interface gets a mixin with just those methods, in the jar of the transformer that added them (see
 * {@code mixin}). Limits: static members and constructors are not added (no local example: tools/dev/agent-tasks/coremod-structural-additions.md); a class whose
 * additions include an interface that no jar with mods owns is left alone.
 */
public final class CoremodAdditionMixins {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("Legacy Connector");
    static final String PACKAGE = "mcc_coremod/";
    /** The run time's per-object state of added fields (over {@code CoremodState}, with initialisers and reflection). */
    static final String STATE = CoremodAddedFields.FIELDS;
    private static final String MIXIN_DESC = "Lorg/spongepowered/asm/mixin/Mixin;";
    /** Minecraft version -> the changes its coremods' transformers make to that Minecraft's classes (this start's scan; absent on cache hits, which need none). */
    private static final Map<String, List<CoremodHookScan.Change>> CHANGES = new ConcurrentHashMap<>();

    private CoremodAdditionMixins() {}

    /** Changes of Forge's own classes and of the old game's libraries: code at the start and the returns of their methods is taken, a library's method changed inside as a whole. */
    private static final Map<String, List<CoremodHookScan.Change>> FORGE_CHANGES = new ConcurrentHashMap<>();

    static void recordForge(String mc, List<CoremodHookScan.Change> changes) {
        FORGE_CHANGES.put(mc, List.copyOf(changes));
    }

    static void record(String mc, List<CoremodHookScan.Change> changes) {
        INTERFACE_ADDED.clear();
        CHANGES.put(mc, List.copyOf(changes));
    }

    /** Linked owner -> the methods (name + linked descriptor) coremods added to it beside an added interface; built on first ask, dropped by clear(). */
    private static final Map<String, Set<String>> INTERFACE_ADDED = new ConcurrentHashMap<>();

    /**
     * Whether a coremod of this start added this public instance method to the Minecraft class {@code owner} (linked names) together with an interface:
     * the mixin of the jar that owns the interface ({@link #addTo}) adds it to the shim class, so a call from any jar of the set links to it (Smart Moving
     * 1.6.4 calls Player API's {@code getMcField} accessor on the client player class itself, not through Player API's interface).
     */
    static boolean addedThroughInterface(String owner, String nameAndDesc) {
        TranslationDeps.record(SetAnswersHosted.COREMOD_ADDED, owner, () -> interfaceAdditions(owner));
        if (CHANGES.isEmpty()) return false;
        return INTERFACE_ADDED.computeIfAbsent(owner, CoremodAdditionMixins::interfaceAdded).contains(nameAndDesc);
    }

    /** What {@link #addedThroughInterface} says about a class, as one answer for a translation's dependency file. */
    static String interfaceAdditions(String owner) {
        if (CHANGES.isEmpty()) return "-";
        Set<String> added = INTERFACE_ADDED.computeIfAbsent(owner, CoremodAdditionMixins::interfaceAdded);
        return added.isEmpty() ? "-" : TranslationDeps.digest(new java.util.TreeSet<>(added).toString());
    }

    private static Set<String> interfaceAdded(String owner) {
        Set<String> out = new HashSet<>();
        for (var e : CHANGES.entrySet()) {
            LegacyVersion version = null;
            for (LegacyVersion v : LegacyVersion.values()) if (v.id().equals(e.getKey())) version = v;
            if (version == null) continue;
            List<String> prefixes = version.linkPrefix().equals(version.shimPrefix()) ? List.of(version.shimPrefix()) : List.of(version.shimPrefix(), version.linkPrefix());
            String legacy = null;
            for (String prefix : prefixes) if (owner.startsWith(prefix)) legacy = owner.substring(prefix.length());
            if (legacy == null) continue;
            for (CoremodHookScan.Change c : e.getValue()) {
                if (!c.before().name.equals(legacy) || c.before().interfaces.containsAll(c.after().interfaces)) continue;
                Set<String> old = new HashSet<>();
                for (MethodNode m : c.before().methods) old.add(m.name + m.desc);
                for (MethodNode m : c.after().methods) {
                    if (old.contains(m.name + m.desc) || m.name.startsWith("<") || (m.access & Opcodes.ACC_PUBLIC) == 0
                            || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;
                    out.add(m.name + linked(m.desc, prefixes.get(prefixes.size() - 1)));
                }
            }
        }
        return out;
    }

    /** A descriptor in Minecraft's legacy names as the linked code spells it: its Minecraft classes under the shim prefix. */
    static String linked(String desc, String prefix) {
        return desc.replace("Lnet/minecraft/", "L" + prefix + "net/minecraft/");
    }

    /** Drops the recorded changes once every jar of the start is translated (they hold two ClassNodes per changed class). */
    public static void clear() {
        INTERFACE_ADDED.clear();
        CHANGES.clear();
        FORGE_CHANGES.clear();
        CoremodAddedFields.clear();
    }

    /** The changes the coremods of a Minecraft version make to its classes (this start's scan), or null. */
    static List<CoremodHookScan.Change> changes(String mc) {
        return CHANGES.get(mc);
    }

    private static String packageOf(LegacyJar jar) {
        return PACKAGE + "j" + Integer.toHexString(jar.fileName().hashCode()) + "/";
    }

    /**
     * Adds the mixin classes (legacy names) for the additions whose interface this jar owns, and for the methods this jar's own transformers added to a
     * class without adding an interface; returns how many.
     */
    static int addTo(LegacyJar jar, Map<String, byte[]> classes, ShimIndex shim) {
        List<CoremodHookScan.Change> changes = CHANGES.get(jar.version.id());
        if (changes == null && !FORGE_CHANGES.containsKey(jar.version.id()) || !jar.hasMods() && jar.containerMod == null) return 0;
        Map<String, ClassNode> mixins = new LinkedHashMap<>();
        Set<String> done = new HashSet<>();
        McpMappings mappings = McpMappings.forVersion(jar.version);
        for (CoremodHookScan.Change c : changes == null ? List.<CoremodHookScan.Change>of() : changes) {
            ClassNode mixin, ends = null;
            try {
                String shimClass = shim != null && shim.contains(jar.version.shimPrefix() + c.before().name) ? jar.version.shimPrefix() + c.before().name
                        : jar.version.linkPrefix() + c.before().name;
                // a method the shim class declares under that name is the shim's own business (its legacy behaviour is implemented there)
                Predicate<String> shimHas = shim == null ? n -> false : n -> {
                    var info = shim.get(shimClass);
                    if (info == null) return false;
                    String prefix = mappings.method(n) + "(";
                    for (String key : info.methods.keySet()) if (key.startsWith(prefix)) return true;
                    return false;
                };
                java.util.function.Function<String, String> selector = CoremodInPlaceSwaps.selector(jar.version, shim);
                boolean ownTransformer = classes.containsKey(c.transformer().replace('.', '/'));
                mixin = mixin(c.before(), c.after(), packageOf(jar), classes.keySet(), done, ownTransformer, shim == null || shim.contains(shimClass), shimHas,
                        selector, c.transformer(), CoremodInPlaceSwaps.inherits(shim, jar.version, c.before().name),
                        CoremodConstructorTails.places(shim, shimClass, selector));
                if (ownTransformer && shim != null && shim.get(shimClass) != null) ends = ends(c, jar, shim, shim.get(shimClass).methods, selector);
            } catch (RuntimeException e) {
                continue; // an unreadable change: the class stays as the shim has it
            }
            put(mixins, mixin);
            put(mixins, ends);
        }
        for (CoremodHookScan.Change c : FORGE_CHANGES.getOrDefault(jar.version.id(), List.of())) {
            var info = shim == null ? null : shim.get(jar.version.shimPrefix() + c.before().name);
            if (info == null || !classes.containsKey(c.transformer().replace('.', '/'))) continue;
            try {
                var selector = CoremodInPlaceSwaps.selector(jar.version, shim);
                ClassNode ends = ends(c, jar, shim, info.methods, selector);
                put(mixins, ends);
                if (CoremodHookScan.ofLibrary(c.before().name)) {
                    put(mixins, CoremodInPlaceSwaps.changedInside(c.before(), c.after(), packageOf(jar), m -> info.methods.containsKey(selector.apply(m)), selector, ends, c.transformer()));
                }
            } catch (RuntimeException e) {
                // an unreadable change: the class stays as the shim has it
            }
        }
        for (ClassNode mixin : mixins.values()) {
            ClassWriter writer = new ClassWriter(0);
            mixin.accept(writer);
            classes.put(mixin.name, writer.toByteArray());
        }
        return mixins.size();
    }

    private static void put(Map<String, ClassNode> mixins, ClassNode mixin) {
        if (mixin == null) return;
        String name = mixin.name;
        for (int n = 2; mixins.containsKey(mixin.name); n++) mixin.name = name + n;
        mixins.put(mixin.name, mixin);
    }

    /**
     * What the change put at the start and before the returns of methods the shim class {@code declared} itself ({@link CoremodMethodEnds}). For the two
     * versions with a shim of their own: an older one's hooks are listed under renamed places, which the run time could not tell from its own.
     */
    private static ClassNode ends(CoremodHookScan.Change c, LegacyJar jar, ShimIndex shim, Map<String, Integer> declared, java.util.function.Function<String, String> selector) {
        if (!hasOwnShim(jar.version)) return null;
        return CoremodMethodEnds.mixin(c.before(), c.after(), packageOf(jar), declaredBy(declared), selector, swappedMethods(c, shim, jar.version), c.transformer());
    }

    private static boolean hasOwnShim(LegacyVersion version) {
        return version == LegacyVersion.V1_7_10 || version == LegacyVersion.V1_12_2;
    }

    private static Set<String> swappedMethods(CoremodHookScan.Change c, ShimIndex shim, LegacyVersion version) {
        String name = c.before().name;
        Set<String> swapped = new HashSet<>();
        for (CoremodInPlaceSwaps.Swap s : CoremodInPlaceSwaps.find(c.before(), c.after(), CoremodInPlaceSwaps.declares(shim, version, name),
                CoremodInPlaceSwaps.inherits(shim, version, name), new ArrayList<>())) swapped.add(s.method());
        return swapped;
    }

    private static Predicate<String> declaredBy(Map<String, Integer> declared) {
        return m -> {
            boolean isStatic = m.startsWith("static ");
            Integer access = declared.get(isStatic ? m.substring("static ".length()) : m);
            return access != null && (access & Opcodes.ACC_ABSTRACT) == 0 && (access & Opcodes.ACC_STATIC) != 0 == isStatic;
        };
    }

    /**
     * The instance methods ({@code name/arity}, the shim's names) of a Minecraft class that answer differently because of what the change put at their start or
     * before their returns ({@link #ends}): the run time asks the shim's method where the modern game has a number of its own.
     */
    static Set<String> endsMethods(CoremodHookScan.Change c, ShimIndex shim, LegacyVersion version) {
        Set<String> out = new java.util.TreeSet<>();
        var info = !hasOwnShim(version) || (c.before().access & Opcodes.ACC_INTERFACE) != 0 ? null : shim.get(version.shimPrefix() + c.before().name);
        if (info == null) return out;
        var selector = CoremodInPlaceSwaps.selector(version, shim);
        Set<String> swapped = swappedMethods(c, shim, version);
        Predicate<String> declares = declaredBy(info.methods);
        for (CoremodMethodEnds.Ends e : CoremodMethodEnds.find(c.before(), c.after(), m -> (m.access & Opcodes.ACC_STATIC) == 0 && !swapped.contains(m.name + m.desc)
                && declares.test(selector.apply(m.name + m.desc)), selector, new ArrayList<>())) {
            String readable = selector.apply(e.method().name + e.method().desc);
            out.add(readable.substring(0, readable.indexOf('(')) + "/" + Type.getArgumentTypes(e.method().desc).length);
        }
        return out;
    }

    /** The mixin for one change, or null when it adds nothing that can be applied; {@code done} keeps members already taken from another pass over the class. */
    static ClassNode mixin(ClassNode before, ClassNode after, String pkg, Set<String> jarClasses, Set<String> done) {
        return mixin(before, after, pkg, jarClasses, done, false, true, n -> false);
    }

    static ClassNode mixin(ClassNode before, ClassNode after, String pkg, Set<String> jarClasses, Set<String> done, boolean ownTransformer, boolean shimHasClass,
            Predicate<String> shimHas) {
        return mixin(before, after, pkg, jarClasses, done, ownTransformer, shimHasClass, shimHas, m -> m, "");
    }

    /**
     * {@code ownTransformer}: the change was made by a transformer of the jar being translated; then the added methods of a class that got no interface are
     * applied as well (a coremod that adds an override or a helper method that its own hooks or mod code call). {@code shimHasClass}: the shim has the class.
     * {@code shimHas}: the shim class declares a method of that (SRG or legacy) name; such a method is left alone (never copied), unless the transformer
     * replaced it: then it is swapped in place ({@link CoremodInPlaceSwaps}; {@code selector} gives its injection target in the translated shim class).
     */
    static ClassNode mixin(ClassNode before, ClassNode after, String pkg, Set<String> jarClasses, Set<String> done, boolean ownTransformer, boolean shimHasClass,
            Predicate<String> shimHas, java.util.function.Function<String, String> selector, String transformer) {
        return mixin(before, after, pkg, jarClasses, done, ownTransformer, shimHasClass, shimHas, selector, transformer, m -> false);
    }

    /** {@code shimInherits}: a shim superclass of the class declares the method ({@code name+desc}, SRG): a replaced one is swapped as an override. */
    static ClassNode mixin(ClassNode before, ClassNode after, String pkg, Set<String> jarClasses, Set<String> done, boolean ownTransformer, boolean shimHasClass,
            Predicate<String> shimHas, java.util.function.Function<String, String> selector, String transformer, Predicate<String> shimInherits) {
        return mixin(before, after, pkg, jarClasses, done, ownTransformer, shimHasClass, shimHas, selector, transformer, shimInherits, d -> CoremodConstructorTails.GIVEN);
    }

    /** {@code constructors}: where the shim class runs code added to a constructor ({@link CoremodConstructorTails#places}). */
    static ClassNode mixin(ClassNode before, ClassNode after, String pkg, Set<String> jarClasses, Set<String> done, boolean ownTransformer, boolean shimHasClass,
            Predicate<String> shimHas, java.util.function.Function<String, String> selector, String transformer, Predicate<String> shimInherits,
            java.util.function.Function<String, String> constructors) {
        if (!shimHasClass) return null;
        List<String> interfaces = new ArrayList<>();
        boolean addedInterface = false;
        for (String i : after.interfaces) {
            if (before.interfaces.contains(i)) continue;
            addedInterface = true;
            if (jarClasses.contains(i) && done.add(before.name + " " + i)) interfaces.add(i);
        }
        boolean methodsOnly = interfaces.isEmpty() && ownTransformer && !addedInterface;
        if (interfaces.isEmpty() && !methodsOnly) return null;
        Set<String> oldFields = new HashSet<>();
        for (FieldNode f : before.fields) oldFields.add(f.name + ":" + f.desc);
        Set<String> added = new HashSet<>();
        for (FieldNode f : after.fields) {
            if (!oldFields.contains(f.name + ":" + f.desc) && (f.access & Opcodes.ACC_STATIC) == 0) added.add(f.name + ":" + f.desc);
        }
        Set<String> oldMethods = new HashSet<>();
        for (MethodNode m : before.methods) oldMethods.add(m.name + m.desc);
        List<String> leftAlone = new ArrayList<>();
        List<CoremodInPlaceSwaps.Swap> swaps = new ArrayList<>();
        for (CoremodInPlaceSwaps.Swap s : CoremodInPlaceSwaps.find(before, after, shimHas, shimInherits, leftAlone)) {
            if (done.add(before.name + " swap " + s.method())) swaps.add(s);
        }
        Map<String, CoremodInPlaceSwaps.Swap> movedOriginals = new java.util.HashMap<>();
        for (CoremodInPlaceSwaps.Swap s : swaps) if (s.moved() != null) movedOriginals.put(s.moved(), s);

        ClassNode mixin = new ClassNode();
        // Mixin takes only an interface mixin for an interface target (a coremod that added a default method or a super interface to one): its added
        // methods stay public default methods, which interface mixins may carry from Java 8 on
        boolean targetInterface = (before.access & Opcodes.ACC_INTERFACE) != 0;
        mixin.version = targetInterface ? Opcodes.V1_8 : Opcodes.V1_6;
        mixin.access = targetInterface ? Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE
                : Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_SUPER;
        mixin.name = pkg + before.name.substring(before.name.lastIndexOf('/') + 1).replace('$', '_') + "Additions";
        mixin.superName = "java/lang/Object";
        mixin.interfaces.addAll(interfaces);
        AnnotationNode target = new AnnotationNode(MIXIN_DESC);
        target.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType(before.name)))));
        mixin.invisibleAnnotations = new ArrayList<>(List.of(target));
        for (AnnotationNode a : CoremodHookDiscovery.annotations(before, after)) {
            if (!done.add(before.name + " @" + a.desc)) continue;
            if (mixin.visibleAnnotations == null) mixin.visibleAnnotations = new ArrayList<>();
            mixin.visibleAnnotations.add(a);
        }
        for (MethodNode m : after.methods) {
            if (oldMethods.contains(m.name + m.desc) || m.name.startsWith("<") || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;
            // a method the shim class declares itself is never copied, also beside an added interface: Mixin would take an added override of the
            // same signature as an implicit overwrite and drop the shim's legacy implementation (its hook is replayed at the place the hook scan
            // lists for it, CoremodHookDiscovery.inherited)
            if (shimHas.test(m.name)) continue;
            if (!done.add(before.name + " " + m.name + m.desc)) continue;
            CoremodInPlaceSwaps.Swap moved = movedOriginals.get(m.name + m.desc);
            if (moved != null) {
                // the original body, moved aside by the transformer: the shim's own method stands for it (an inherited one: the superclass's)
                mixin.methods.add(moved.inherited() ? CoremodInPlaceSwaps.superCall(m, after.superName, moved) : CoremodInPlaceSwaps.movedOriginal(m, before.name, moved));
                continue;
            }
            mixin.methods.add(copy(m, before.name, added, mixin));
        }
        for (CoremodInPlaceSwaps.Swap s : swaps) {
            if (!s.inherited()) {
                CoremodInPlaceSwaps.apply(mixin, after, s, selector.apply(s.method()));
                continue;
            }
            // the shim class inherits the method: the transformer's body becomes its override, like a method the transformer added
            for (MethodNode m : after.methods) if ((m.name + m.desc).equals(s.method()) && done.add(before.name + " " + m.name + m.desc)) mixin.methods.add(copy(m, before.name, added, mixin));
        }
        // code inserted at the end of a constructor runs at the end of the shim class's own (CoremodConstructorTails)
        List<String> ctorLeftAlone = new ArrayList<>();
        int tails = 0;
        for (CoremodConstructorTails.Tail tail : CoremodConstructorTails.find(before, after, constructors, jarClasses::contains, ctorLeftAlone)) {
            if (!done.add(before.name + " ctor " + tail.desc())) continue;
            CoremodConstructorTails.apply(mixin, before.name, tail, tails++, code -> state(code, before.name, added));
        }
        int builds = 0;
        for (CoremodConstructorTails.Built b : CoremodConstructorTails.built(before, after, constructors, jarClasses::contains)) {
            if (!done.add(before.name + " ctor " + b.constructor() + " new " + b.was() + b.desc() + "@" + b.ordinal())) continue;
            CoremodConstructorTails.apply(mixin, b, builds++, constructors.apply(b.constructor()), selector);
        }
        if (builds > 0) LOG.info("Legacy Connector: coremod transformer {}: {} object(s) the constructors of {} make are the mod's own", transformer.isEmpty() ? "?" : transformer, builds, before.name);
        if (tails > 0 || !ctorLeftAlone.isEmpty()) {
            LOG.info("Legacy Connector: coremod transformer {} added code at the end of {} constructor(s) of {}{}", transformer.isEmpty() ? "?" : transformer, tails,
                    before.name, ctorLeftAlone.isEmpty() ? "" : "; left alone: " + ctorLeftAlone);
        }
        if (!swaps.isEmpty() || !leftAlone.isEmpty()) {
            LOG.info("Legacy Connector: coremod transformer {} replaced {} method(s) of {}: swapped in place on the shim class: {}{}", transformer.isEmpty() ? "?" : transformer,
                    swaps.size() + leftAlone.size(), before.name, swaps.stream().map(CoremodInPlaceSwaps.Swap::method).toList(), leftAlone.isEmpty() ? "" : "; left alone: " + leftAlone);
        }
        if (methodsOnly && mixin.methods.isEmpty() && mixin.visibleAnnotations == null) return null;
        return mixin;
    }

    /** A method of the transformed class as a public method of the mixin (added fields read through the per-object state). */
    private static MethodNode copy(MethodNode m, String owner, Set<String> added, ClassNode mixin) {
        MethodNode copy = new MethodNode((m.access & ~(Opcodes.ACC_FINAL | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC, m.name, m.desc, m.signature,
                m.exceptions == null ? null : m.exceptions.toArray(new String[0]));
        m.accept(copy);
        state(copy.instructions, owner, added);
        copy.maxStack += 2;
        for (AbstractInsnNode insn : copy.instructions) if (insn instanceof InvokeDynamicInsnNode && mixin.version < Opcodes.V1_8) mixin.version = Opcodes.V1_8;
        return copy;
    }

    /** Reads and writes of an added instance field become calls of the per-object state (the same calls as direct accesses elsewhere: {@link CoremodAddedFields}). */
    private static void state(InsnList code, String owner, Set<String> added) {
        for (AbstractInsnNode insn : code.toArray()) {
            if (!(insn instanceof FieldInsnNode f) || !f.owner.equals(owner) || !added.contains(f.name + ":" + f.desc)) continue;
            if (f.getOpcode() != Opcodes.GETFIELD && f.getOpcode() != Opcodes.PUTFIELD) continue;
            code.insert(insn, CoremodAddedFields.access(f, owner));
            code.remove(insn);
        }
    }

    /**
     * Makes the linker see what the generated mixins among {@code nodes} (this jar's own, already in the jar's names) add: each public instance method is
     * recorded on every target class, so the mod's calls of it link to the added method instead of a stub of a missing member (a coremod that adds
     * methods to vanilla containers and calls them from its own code). Returns how many methods were recorded.
     */
    static int registerAdded(java.util.Collection<ClassNode> nodes, Hierarchy hierarchy) {
        int n = 0;
        for (ClassNode node : nodes) {
            if (!node.name.startsWith(PACKAGE) || node.invisibleAnnotations == null) continue;
            List<String> targets = new ArrayList<>();
            for (AnnotationNode a : node.invisibleAnnotations) {
                if (!MIXIN_DESC.equals(a.desc) || a.values == null) continue;
                for (int i = 0; i + 1 < a.values.size(); i += 2) {
                    if (!"value".equals(a.values.get(i)) || !(a.values.get(i + 1) instanceof List<?> list)) continue;
                    for (Object t : list) if (t instanceof Type type) targets.add(type.getInternalName());
                }
            }
            for (MethodNode m : node.methods) {
                if (m.name.startsWith("<") || (m.access & Opcodes.ACC_STATIC) != 0 || (m.access & Opcodes.ACC_PUBLIC) == 0) continue;
                for (String target : targets) {
                    hierarchy.addMixinMethod(target, m.name + m.desc);
                    n++;
                }
            }
        }
        return n;
    }

    /** The mixin config of the generated classes among {@code translated} (class names of the translated jar), or null when the jar has none. */
    static byte[] config(LegacyJar jar, Set<String> translated) {
        String pkg = packageOf(jar);
        List<String> names = new ArrayList<>();
        for (String name : translated) if (name.startsWith(pkg)) names.add(name.substring(pkg.length()));
        if (names.isEmpty()) return null;
        StringBuilder json = new StringBuilder("{\"required\":false,\"minVersion\":\"0.8\",\"compatibilityLevel\":\"JAVA_8\",\"package\":\"");
        json.append(pkg.substring(0, pkg.length() - 1).replace('/', '.')).append("\",\"mixins\":[");
        for (int i = 0; i < names.size(); i++) json.append(i == 0 ? "" : ",").append('"').append(names.get(i)).append('"');
        json.append("],\"injectors\":{\"defaultRequire\":0}}");
        return json.toString().getBytes(StandardCharsets.UTF_8);
    }

    static String configName(LegacyJar jar) {
        return LegacyMixinConfigs.PREFIX + jar.fileName().replaceAll("(?i)\\.jar$", "").replaceAll("[^A-Za-z0-9_-]", "_") + ".coremod-additions.json";
    }
}
