package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.TreeSet;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Soft link for Forge 1.20.1 mods. A reference to Minecraft 1.21.1 or NeoForge that does not exist (a class, method or field removed or changed in
 * signature) used to count against the whole mod: the first execution threw {@code NoSuchMethodError}, and a class that merely mentions a missing
 * class in a way the verifier checks failed to load, taking the registration of the mod's content down with it. After the migration has done its
 * renames and rewrites, whatever still cannot link is replaced by a stand-in, so the mod loads and registers its content and only the feature that
 * needs the symbol is lost:
 * <ul>
 *   <li>a call of a missing method throws an {@link UnsupportedOperationException} naming the symbol, when (and only when) it is executed;</li>
 *   <li>a read of a missing field yields the default of its type (null, 0, false), a write is dropped;</li>
 *   <li>an instruction that needs a class 1.21.1 does not have ({@code new}, cast, array, class literal, call on it) throws the same way,
 *       {@code instanceof} is false, a {@code catch} of it is dropped, and as a supertype it becomes {@code Object} (an interface is removed).</li>
 * </ul>
 * Only symbols the layer can prove absent are touched: the owner must be a class of the mod or of the 1.21.1 index ({@link McMembers1201}) and every
 * class on the way up must be known; a chain that leaves into another mod or a library is left as it was. A symbol that resolves is never changed.
 * Each stand-in is reported, one line per symbol ({@link Stats#lines}); a mod with any is "loads" at best.
 */
public final class SoftLink1201 implements Opcodes {
    static final String RUNTIME = Mc1201Tables.HELPER_PACKAGE + "SoftLink1201Runtime";
    private static final String[] HOST_PREFIXES = {"net/minecraft/", "net/neoforged/neoforge/", "com/mojang/blaze3d/", "com/mojang/math/"};
    /** FancyModLoader and the event bus: not in the member index, so only their classes are checked, against the ones the platform has. */
    private static final String[] LOADER_PREFIXES = {"net/neoforged/fml/", "net/neoforged/bus/"};
    private static final Set<String> OBJECT_METHODS = Set.of("equals(Ljava/lang/Object;)Z", "hashCode()I", "toString()Ljava/lang/String;",
            "getClass()Ljava/lang/Class;", "notify()V", "notifyAll()V", "wait()V", "wait(J)V", "wait(JI)V", "clone()Ljava/lang/Object;", "finalize()V");
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";

    /** What was replaced, for the report. */
    static final class Stats {
        final Set<String> missingClasses = new TreeSet<>();
        final Set<String> missingMethods = new TreeSet<>();
        final Set<String> missingFields = new TreeSet<>();
        /** The missing fields a mod writes (put instructions or setter handles): a stand-in drops those writes, so the report says so. */
        final Set<String> writtenFields = new TreeSet<>();
        /** The missing fields a mod reads. A field in both sets is read and written. */
        final Set<String> readFields = new TreeSet<>();
        /** Calls and field accesses reconnected to the member that took their place ({@link CallAdapter1201}): symbol, new descriptor, what changed. */
        final Set<String> adapted = new TreeSet<>();
        /**
         * Call sites whose reconnection cannot give the old answer: a boolean method that became void answers false there ({@code
         * CallAdapter1201.Conv.FALSE_RESULT}); a mod branching on it may take another branch than in 1.20.1. One line per site (caller and callee).
         */
        final Set<String> losses = new TreeSet<>();
        int sites;
        /** The subset of the symbols above that a mixin class's handler bodies refer to (kind and symbol as in {@link #symbolList()}). */
        final Set<String> mixinSymbols = new TreeSet<>();
        /**
         * Where each stubbed symbol (kind and symbol as in {@link #symbolList()}) is referred to: {@code class.method(desc)} per site, for the offline gap
         * report, which judges a symbol whose every site is data generation code like the data generators' own references. Not read by the translation.
         */
        final Map<String, Set<String>> symbolSites = new java.util.TreeMap<>();

        /** Records the symbols {@code method} added to the sets (they were emptied before it ran) as sites of {@code site}, then puts the earlier ones back. */
        void recordSites(String site, Set<String> classes, Set<String> methods, Set<String> fields) {
            for (String c : missingClasses) symbolSites.computeIfAbsent("class " + c, k -> new TreeSet<>()).add(site);
            for (String m : missingMethods) symbolSites.computeIfAbsent("method " + m, k -> new TreeSet<>()).add(site);
            for (String f : missingFields) symbolSites.computeIfAbsent("field " + f, k -> new TreeSet<>()).add(site);
            missingClasses.addAll(classes);
            missingMethods.addAll(methods);
            missingFields.addAll(fields);
        }

        int symbols() {
            return missingClasses.size() + missingMethods.size() + missingFields.size();
        }

        /** One report line per stubbed symbol. */
        List<String> lines() {
            List<String> out = new ArrayList<>();
            for (String c : missingClasses) out.add("Soft link: class " + c.replace('/', '.') + " does not exist in 1.21.1; stand-in throws when used");
            for (String m : missingMethods) out.add("Soft link: method " + m.replace('/', '.') + " does not exist in 1.21.1; stand-in returns the receiver (fluent), does nothing (void), answers an empty/zero default (pure query) or throws a named SoftLinkException when called (see Soft link policy)");
            for (String f : missingFields) out.add("Soft link: field " + f.replace('/', '.') + " does not exist in 1.21.1; " + fieldEffect(f));
            for (String a : adapted) out.add("Reconnected: " + a.replace('/', '.'));
            for (String l : losses) out.add("Loss: " + l.replace('/', '.'));
            return out;
        }

        /** What a stand-in field does for this mod: reads give the default value; a field the mod also writes keeps its values in the side store. */
        private String fieldEffect(String field) {
            boolean written = writtenFields.contains(field), read = readFields.contains(field) || !written;
            return read && written ? "read and written: kept per object in the layer's side store (a read gives what the mod wrote, the default before)"
                    : written ? "written only: kept in the side store, nothing reads it" : "reads give the default value";
        }

        /** {@code class owner}, {@code method owner.name(desc)}, {@code field owner.name:desc} per symbol (the offline gap report keeps them as unresolved). */
        List<String> symbolList() {
            List<String> out = new ArrayList<>();
            for (String c : missingClasses) out.add("class " + c);
            for (String m : missingMethods) out.add("method " + m);
            for (String f : missingFields) out.add("field " + f);
            return out;
        }

        /** Counts per treatment, set by {@link SoftLink1201#finishStats}. */
        final Map<String, Integer> treatments = new java.util.TreeMap<>();
        final Map<String, List<String>> treatedExamples = new java.util.TreeMap<>();

        String summary() {
            return missingClasses.size() + " class(es), " + missingMethods.size() + " method(s), " + missingFields.size() + " field(s) in " + sites + " place(s)";
        }
    }

    private enum Res { FOUND, MISSING, UNKNOWN }

    private final Mc1201Hierarchy hierarchy;
    private final Map<String, ClassNode> mod = new HashMap<>();
    final Stats stats = new Stats();

    /**
     * What the jar's own mixins add to their target classes: the interfaces a mixin class implements (KubeJS's {@code ItemStackKJS} on
     * {@code ItemStack}, whose default methods the mod calls on an {@code ItemStack} receiver) and the methods it declares that are not
     * {@code @Shadow}. Those members exist once Mixin has run, so a call to them links.
     */
    private final Map<String, Set<String>> mixinSupers = new HashMap<>();
    private final Map<String, Set<String>> mixinMethods = new HashMap<>();
    private final PeerMixins peerMixins;
    /** The jar's own classes as they came in: a peer's copy of one is not the peer's. */
    private final Set<String> ownNames;

    /** Whether a mixin of another jar adds the method to the class (null: any method). A question of the per-jar cache: asked when nothing else has it. */
    private boolean peerAdds(String owner, String key) {
        for (String mixin : peerMixins.adding(owner, key)) if (!ownNames.contains(mixin)) return true;
        return false;
    }

    private boolean mixinAdds(String owner, String key) {
        return mixinMethods.getOrDefault(owner, Set.of()).contains(key);
    }

    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";

    /**
     * The layer's own classes the translation puts above a mod class (the shim's {@code INBTSerializable} facade, ...), with their members. Without it
     * such an interface answered "unknown" for every inherited member, so a mod class implementing it never had a missing inherited method
     * stubbed or reported: the call stayed and failed with NoSuchMethodError when it ran.
     */
    private org.kylebeep.legacyconnector.loader.shim.ShimIndex shim;

    /**
     * The layer's own classes ({@code org/kylebeep/legacyconnector/...}: stand-ins such as {@code CompatBufferBuilder}, migration helpers) with their
     * members, when the offline link check has indexed them (CheckJar, from the compiled runtime classes); null in the game. The shim index holds only
     * the hand-written shim ({@code legacyconnector/...}), so a reference to a member a stand-in lacks answered "unknown" and the probe counted the jar as
     * linking (VoxelMap 1.16's reads of BufferBuilder's {@code vertexCounts} and {@code buffer}, absent on CompatBufferBuilder). With it such a member is
     * missing, as on a game class.
     */
    private static volatile org.kylebeep.legacyconnector.loader.shim.ShimIndex layerIndex;

    /** Sets {@link #layerIndex} (the offline link check only). */
    public static void layerIndex(org.kylebeep.legacyconnector.loader.shim.ShimIndex index) {
        layerIndex = index;
    }

    /** Judges the layer's classes by the shim index (see {@link #shim}). */
    SoftLink1201 shim(org.kylebeep.legacyconnector.loader.shim.ShimIndex index) {
        this.shim = index;
        return this;
    }

    private Mc1201Tables tables;

    /** The forward stages' tables: a removed method whose super calls a {@code @special} row answers gets that row's body (see {@link #call}). */
    SoftLink1201 tables(Mc1201Tables t) {
        this.tables = t;
        return this;
    }

    /** Every field the mod set ({@code owner.name:desc} as written): a missing one of these keeps its value in the side store when the mod reads it too. */
    private final Set<String> writtenByMod = new HashSet<>();

    SoftLink1201(Iterable<ClassNode> nodes, Mc1201Hierarchy hierarchy) {
        this.hierarchy = hierarchy;
        for (ClassNode n : nodes) mod.put(n.name, n);
        for (ClassNode n : nodes) {
            for (MethodNode m : n.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode in : m.instructions) {
                    if (in instanceof FieldInsnNode f && (f.getOpcode() == PUTFIELD || f.getOpcode() == PUTSTATIC)) writtenByMod.add(f.owner + "." + f.name + ":" + f.desc);
                }
            }
        }
        for (ClassNode n : nodes) {
            List<String> targets = mixinTargets(n);
            if (targets.isEmpty()) continue;
            for (String t : targets) {
                mixinSupers.computeIfAbsent(t, k -> new LinkedHashSet<>()).addAll(mixinInterfaces(n));
                Set<String> ms = mixinMethods.computeIfAbsent(t, k -> new HashSet<>());
                for (MethodNode m : n.methods) {
                    if (m.name.startsWith("<") || shadow(m)) continue;
                    ms.add(m.name + m.desc);
                }
            }
        }
        // the methods the other jars' mixins add (an add-on calls KubeJS's Player.kjs$getData(), which KubeJS's own mixin puts on Player). Only those
        // exact methods: a peer's interfaces would make every member asked through them "unknown" (the peer records hold few members), which leaves
        // a missing member unpatched
        peerMixins = PeerMixins.of(hierarchy.peerClasses());
        ownNames = Set.copyOf(mod.keySet());
    }

    /**
     * A method a mixin class adds to its target under its own name: none of Mixin's annotations, or only {@code @Unique}. Injector handlers are merged
     * under other names, {@code @Overwrite} replaces a method the target has, accessors and invokers stand for target members.
     */
    static boolean addedByMixin(MethodNode m) {
        if (m.name.startsWith("<") || (m.access & ACC_ABSTRACT) != 0) return false;
        for (List<AnnotationNode> as : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (as == null) continue;
            for (AnnotationNode a : as) if (a.desc.startsWith("Lorg/spongepowered/") && !a.desc.equals("Lorg/spongepowered/asm/mixin/Unique;")) return false;
        }
        return true;
    }

    /** A {@code @Shadow} member of a mixin: it names the target's, it adds nothing. */
    static boolean shadow(MethodNode m) {
        return has(m.visibleAnnotations, SHADOW) || has(m.invisibleAnnotations, SHADOW);
    }

    private static boolean has(List<AnnotationNode> as, String desc) {
        if (as == null) return false;
        for (AnnotationNode a : as) if (desc.equals(a.desc)) return true;
        return false;
    }

    /** What a mixin class of an installed native jar adds to its targets, as a peer's record says it (names, no code); null for a class that is no mixin. */
    public static org.kylebeep.legacyconnector.loader.shim.ClassInfo mixinInfo(byte[] data) {
        ClassNode n = new ClassNode();
        new org.objectweb.asm.ClassReader(data).accept(n, org.objectweb.asm.ClassReader.SKIP_CODE | org.objectweb.asm.ClassReader.SKIP_DEBUG);
        List<String> targets = mixinTargets(n);
        if (targets.isEmpty()) return null;
        var info = new org.kylebeep.legacyconnector.loader.shim.ClassInfo(n.name, n.superName, List.copyOf(n.interfaces), n.access);
        Set<String> added = new HashSet<>();
        for (MethodNode m : n.methods) if (addedByMixin(m)) added.add(m.name + m.desc);
        // and what the interfaces it implements declare: Fabric API puts most of its members on the game's classes that way
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(mixinInterfaces(n));
        Set<String> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            String name = todo.poll();
            NativeClasses1201.Info i = seen.add(name) ? NativeClasses1201.declared(name) : null;
            if (i == null) continue;
            for (String m : i.methods()) if (!i.statics().contains(m) && !i.hidden().contains(m) && m.charAt(0) != '<') added.add(m);
            todo.addAll(i.supers());
        }
        info.mixinTargets = targets;
        info.mixinMethods = added;
        return info;
    }

    /** The interfaces a mixin class puts on its targets: those it implements, and those of {@code @Implements(@Interface(iface = ...))}. */
    static List<String> mixinInterfaces(ClassNode n) {
        List<String> out = new ArrayList<>(n.interfaces == null ? List.of() : n.interfaces);
        for (List<AnnotationNode> as : java.util.Arrays.asList(n.invisibleAnnotations, n.visibleAnnotations)) {
            if (as == null) continue;
            for (AnnotationNode a : as) {
                if (!a.desc.equals("Lorg/spongepowered/asm/mixin/Implements;") || a.values == null || !(a.values.get(1) instanceof List<?> l)) continue;
                for (Object o : l) {
                    if (!(o instanceof AnnotationNode i) || i.values == null) continue;
                    for (int k = 0; k + 1 < i.values.size(); k += 2) if (i.values.get(k + 1) instanceof Type t) out.add(t.getInternalName());
                }
            }
        }
        return out;
    }

    /** The classes a {@code @Mixin} class targets ({@code value} and {@code targets}), slashed; empty for any other class. */
    static List<String> mixinTargets(ClassNode n) {
        List<String> out = new ArrayList<>();
        for (List<AnnotationNode> as : java.util.Arrays.asList(n.invisibleAnnotations, n.visibleAnnotations)) {
            if (as == null) continue;
            for (AnnotationNode a : as) {
                if (!MIXIN.equals(a.desc) || a.values == null) continue;
                for (int i = 0; i + 1 < a.values.size(); i += 2) {
                    Object v = a.values.get(i + 1);
                    if (!(v instanceof List<?> l)) continue;
                    for (Object o : l) {
                        if (o instanceof Type t && t.getSort() == Type.OBJECT) out.add(t.getInternalName());
                        else if (o instanceof String str) out.add(str.replace('.', '/'));
                    }
                }
            }
        }
        return out;
    }

    // ---- resolution ------------------------------------------------------------------------------------------------------------

    private static boolean hostName(String name) {
        for (String p : HOST_PREFIXES) if (name.startsWith(p)) return true;
        return false;
    }

    private static boolean loaderName(String name) {
        for (String p : LOADER_PREFIXES) if (name.startsWith(p)) return true;
        return false;
    }

    /** Replaced by unit tests, whose class path has neither the loader nor the bus. */
    static Predicate<String> platform = NativeClasses1201::platformHas;

    /** Only where the platform's loader and bus can be seen at all: a classpath without them must not make every class of theirs missing. */
    private static boolean loaderLacks(String name) {
        return !platform.test(name) && platform.test("net/neoforged/fml/ModList") && platform.test("net/neoforged/bus/api/Event");
    }

    /**
     * A class of the 1.21.1 namespaces that exists neither in the mod nor in Minecraft/NeoForge, or a class in the packages of an installed native library
     * that its native build does not have (an add-on written against the library's 1.20.1 API, whose 1.20.1 build is left out for the native one), and that
     * no other translated jar of the set declares.
     */
    private boolean missingClass(String name) {
        if (name == null || name.startsWith("[")) return false;
        if (mod.containsKey(name)) return unloadable(name);
        if (hostName(name)) return !McMembers1201.hasClass(name);
        if (loaderName(name)) return loaderLacks(name);
        if (name.startsWith("java/") || name.startsWith("javax/") || mod.containsKey(name) || hierarchy.knows(name)) return false;
        return Boolean.FALSE.equals(NativeClasses1201.presence(name));
    }

    private final Map<String, Boolean> unloadable = new HashMap<>();

    /**
     * A class of the jar that cannot be loaded because of what it extends: its superclass is missing, is an interface in the native build (Refined Storage
     * 2 made {@code NetworkNode} an interface; a 1.20.1 add-on's node class extends it: IncompatibleClassChangeError), or is such a class of the jar
     * itself. It counts as missing for the soft link: its uses in the other classes get stand-ins and the member types naming it are written as
     * {@code Object}, so reflection over those classes (FML's automatic subscribers) does not try to load it.
     */
    private boolean unloadable(String name) {
        Boolean known = unloadable.get(name);
        if (known != null) return known;
        unloadable.put(name, Boolean.FALSE); // a cycle is not a reason
        ClassNode n = mod.get(name);
        boolean r = false;
        if (n != null && n.superName != null && (n.access & ACC_INTERFACE) == 0) {
            String sup = n.superName;
            if (mod.containsKey(sup)) r = unloadable(sup);
            else if (!hierarchy.knows(sup) && !sup.startsWith("java/")) {
                NativeClasses1201.Info info = hostName(sup) ? null : NativeClasses1201.info(sup);
                r = missingClass(sup) || (info != null && info.isInterface());
            }
        }
        unloadable.put(name, r);
        return r;
    }

    private boolean missingType(Type t) {
        if (t.getSort() == Type.ARRAY) t = t.getElementType();
        return t.getSort() == Type.OBJECT && missingClass(t.getInternalName());
    }

    private String missingIn(String desc) {
        for (Type t : Type.getArgumentTypes(desc)) if (missingType(t)) return element(t);
        Type r = Type.getReturnType(desc);
        return missingType(r) ? element(r) : null;
    }

    private static String element(Type t) {
        return (t.getSort() == Type.ARRAY ? t.getElementType() : t).getInternalName();
    }

    private Res resolve(String owner, String key, boolean method, Set<String> seen) {
        if (owner == null) return Res.UNKNOWN;
        if (owner.equals("java/lang/Object")) return method && OBJECT_METHODS.contains(key) ? Res.FOUND : Res.MISSING;
        if (!seen.add(owner)) return Res.MISSING;
        if (owner.startsWith("java/") || owner.startsWith("javax/")) return resolveJdk(owner, key, method);
        if (shim != null && !mod.containsKey(owner) && (owner.startsWith("legacyconnector/") || owner.startsWith("org/kylebeep/legacyconnector/"))) {
            org.kylebeep.legacyconnector.loader.shim.ClassInfo info = shim.get(owner);
            if (info != null) {
                if ((method ? info.methods : info.fields).containsKey(key)) return Res.FOUND;
                Res result = Res.MISSING;
                List<String> above = new ArrayList<>(info.interfaces);
                if (info.superName != null) above.add(0, info.superName);
                for (String s : above) {
                    Res r = resolve(s, key, method, seen);
                    if (r == Res.FOUND) return Res.FOUND;
                    if (r == Res.UNKNOWN) result = Res.UNKNOWN;
                }
                return result;
            }
        }
        org.kylebeep.legacyconnector.loader.shim.ShimIndex layer = layerIndex;
        if (layer != null && !mod.containsKey(owner) && owner.startsWith("org/kylebeep/legacyconnector/")) {
            org.kylebeep.legacyconnector.loader.shim.ClassInfo info = layer.get(owner);
            if (info != null) {
                if ((method ? info.methods : info.fields).containsKey(key)) return Res.FOUND;
                if (method && mixinAdds(owner, key)) return Res.FOUND;
                Res result = Res.MISSING;
                List<String> above = new ArrayList<>(info.interfaces);
                if (info.superName != null) above.add(0, info.superName);
                above.addAll(mixinSupers.getOrDefault(owner, Set.of()));
                for (String s : above) {
                    Res r = resolve(s, key, method, seen);
                    if (r == Res.FOUND) return Res.FOUND;
                    if (r == Res.UNKNOWN) result = Res.UNKNOWN;
                }
                return method && peerAdds(owner, key) ? Res.FOUND : result;
            }
        }
        ClassNode n = mod.get(owner);
        if (n != null) {
            if (method) {
                for (MethodNode m : n.methods) if ((m.name + m.desc).equals(key)) return Res.FOUND;
            } else {
                for (FieldNode f : n.fields) if ((f.name + ":" + f.desc).equals(key)) return Res.FOUND;
            }
        } else {
            McMembers1201.Members mm = McMembers1201.get(owner);
            if (mm == null) {
                Res nat = method ? resolveNative(owner, key, seen) : resolveNativeField(owner, key, seen);
                if (nat == Res.FOUND || !mixinSupers.containsKey(owner) && !mixinMethods.containsKey(owner) && !peerAdds(owner, null)) return nat;
            } else if ((method ? mm.methods() : mm.fields()).contains(key)) return Res.FOUND;
            // a method the layer's own mixins put back on a game class (E rows of mixin-targets.tsv): present at run time
            if (method && mm != null && key.indexOf('(') > 0 && org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap
                    .emulated(owner, key.substring(0, key.indexOf('('))).contains(key.substring(key.indexOf('(')))) return Res.FOUND;
        }
        Res result = Res.MISSING;
        if (n == null && McMembers1201.get(owner) == null && NativeClasses1201.info(owner) == null) {
            // a class neither Minecraft nor a native library holds, that a mixin of the jar targets (GTCEu's mixin on its nested Registrate's AbstractRegistrate):
            // another legacy jar's class, whose members are not known here; what the mixin adds is checked first, then the answer is unknown, never missing
            result = Res.UNKNOWN;
        }
        if (method && mixinAdds(owner, key)) return Res.FOUND;
        for (String s : mixinSupers.getOrDefault(owner, Set.of())) {
            Res r = resolve(s, key, method, seen);
            if (r == Res.FOUND) return Res.FOUND;
            if (r == Res.UNKNOWN) result = Res.UNKNOWN;
        }
        for (String s : hierarchy.supers(owner)) {
            Res r = resolve(s, key, method, seen);
            if (r == Res.FOUND) return Res.FOUND;
            if (r == Res.UNKNOWN && !(belowTheGame(s) && namesGameType(key))) result = Res.UNKNOWN;
        }
        // last: a member some super class has needs no question about the other jars
        return method && peerAdds(owner, key) ? Res.FOUND : result;
    }

    /** Libraries Minecraft is built on (netty, DataFixerUpper, Brigadier, JOML, Guava, fastutil...): none of their classes is indexed here. */
    private static final List<String> GAME_LIBRARIES = List.of("io/netty/", "com/mojang/serialization/", "com/mojang/datafixers/", "com/mojang/brigadier/",
            "com/mojang/authlib/", "com/mojang/logging/", "org/joml/", "com/google/", "it/unimi/", "org/apache/", "org/lwjgl/", "org/slf4j/");

    /**
     * A supertype from a library the game is built on. Such a class cannot declare a member whose signature names a Minecraft or NeoForge type, so it
     * does not make such a member's answer unknown ({@code FriendlyByteBuf extends ByteBuf}: its 1.20.1 {@code readNbt(NbtAccounter)CompoundTag} is
     * missing, not perhaps netty's).
     */
    static boolean belowTheGame(String owner) {
        for (String p : GAME_LIBRARIES) if (owner.startsWith(p)) return true;
        return false;
    }

    static boolean namesGameType(String key) {
        int i = key.indexOf('(');
        String desc = i >= 0 ? key.substring(i) : key.substring(key.indexOf(':') + 1);
        return desc.contains("Lnet/minecraft/") || desc.contains("Lnet/neoforged/") || desc.contains("Lcom/mojang/blaze3d/");
    }

    /**
     * A method of a class of an installed native library: declared there, or by a supertype. Supertypes the native jars do not hold are asked like any other
     * owner (Minecraft's through its index); a JDK supertype other than {@code Object}, or anything unknown, makes the answer UNKNOWN. Fields are not judged
     * (the native index keeps methods only).
     */
    private Res resolveNative(String owner, String key, Set<String> seen) {
        NativeClasses1201.Info info = NativeClasses1201.info(owner);
        if (info == null) return Res.UNKNOWN;
        if (info.methods().contains(key)) return Res.FOUND;
        Res result = Res.MISSING;
        for (String s : info.supers()) {
            // a JDK supertype (Comparable, Iterable...) is judged by the JDK's own class (resolveJdk)
            Res r = resolve(s, key, true, seen);
            if (r == Res.FOUND) return Res.FOUND;
            if (r == Res.UNKNOWN) result = Res.UNKNOWN;
        }
        return result;
    }

    /**
     * A member of a JDK class (a supertype of a mod or native library class: {@code Comparable}, {@code Iterable}): the JDK of this launch answers, through
     * the platform class loader, the class and every supertype included. UNKNOWN only when the class cannot be read there.
     */
    private static Res resolveJdk(String owner, String key, boolean method) {
        Class<?> c;
        try {
            c = Class.forName(owner.replace('/', '.'), false, ClassLoader.getPlatformClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return Res.UNKNOWN;
        }
        Deque<Class<?>> todo = new ArrayDeque<>(List.of(c));
        Set<Class<?>> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            Class<?> k = todo.poll();
            if (!seen.add(k)) continue;
            try {
                if (method) {
                    for (java.lang.reflect.Method m : k.getDeclaredMethods()) {
                        if (java.lang.reflect.Modifier.isPrivate(m.getModifiers())) continue;
                        if ((m.getName() + Type.getMethodDescriptor(m)).equals(key)) return Res.FOUND;
                    }
                } else {
                    for (java.lang.reflect.Field f : k.getDeclaredFields()) {
                        if (java.lang.reflect.Modifier.isPrivate(f.getModifiers())) continue;
                        if ((f.getName() + ":" + Type.getDescriptor(f.getType())).equals(key)) return Res.FOUND;
                    }
                }
            } catch (LinkageError | SecurityException e) {
                return Res.UNKNOWN;
            }
            if (k.getSuperclass() != null) todo.add(k.getSuperclass());
            todo.addAll(List.of(k.getInterfaces()));
        }
        return method && OBJECT_METHODS.contains(key) ? Res.FOUND : Res.MISSING;
    }

    /** A field of a class of an installed native library, declared there or by a supertype; UNKNOWN when the native index has no fields for it. */
    private Res resolveNativeField(String owner, String key, Set<String> seen) {
        NativeClasses1201.Info info = NativeClasses1201.info(owner);
        if (info == null || info.fields() == null) return Res.UNKNOWN;
        if (info.fields().contains(key)) return Res.FOUND;
        Res result = Res.MISSING;
        for (String s : info.supers()) {
            // a JDK supertype (Comparable, Iterable...) is judged by the JDK's own class (resolveJdk)
            Res r = resolve(s, key, false, seen);
            if (r == Res.FOUND) return Res.FOUND;
            if (r == Res.UNKNOWN) result = Res.UNKNOWN;
        }
        return result;
    }

    // ---- reconnection (CallAdapter1201) ----------------------------------------------------------------------------------------

    /** The 1.21.1 side as the call adapter sees it: methods and fields of Minecraft/NeoForge (member index) and of installed native libraries. */
    private final CallAdapter1201.Lookup adapterLookup = new CallAdapter1201.Lookup() {
        @Override
        public java.util.Collection<String> candidates(String owner, String name) {
            Set<String> out = new LinkedHashSet<>();
            Deque<String> todo = new ArrayDeque<>(List.of(owner));
            Set<String> seen = new HashSet<>();
            boolean ctor = name.equals("<init>");
            while (!todo.isEmpty() && seen.size() < 48) {
                String o = todo.poll();
                if (o == null || !seen.add(o) || o.equals("java/lang/Object")) continue;
                McMembers1201.Members mm = McMembers1201.get(o);
                NativeClasses1201.Info info = mm == null ? NativeClasses1201.info(o) : null;
                if (mm != null) {
                    for (String key : mm.methods()) {
                        if (!key.startsWith(name + "(")) continue;
                        Boolean st = McMembers1201.isStatic(o, key);
                        if (st == null) continue;
                        out.add((st ? "!" : "") + key.substring(name.length()));
                    }
                    if (!ctor) todo.addAll(hierarchy.supers(o));
                } else if (info != null) {
                    for (String key : info.methods()) {
                        if (!key.startsWith(name + "(") || !info.callable(key)) continue;
                        out.add((info.statics().contains(key) ? "!" : "") + key.substring(name.length()));
                    }
                    if (!ctor) todo.addAll(info.supers());
                }
                if (ctor) break;
            }
            return out;
        }

        @Override
        public boolean assignable(String from, String to) {
            if (from == null || to == null) return false;
            if (from.equals(to)) return true;
            if (from.startsWith("[") || to.startsWith("[")) return false;
            if (from.startsWith("java/") && to.startsWith("java/")) {
                try {
                    ClassLoader platform = ClassLoader.getPlatformClassLoader();
                    return Class.forName(to.replace('/', '.'), false, platform).isAssignableFrom(Class.forName(from.replace('/', '.'), false, platform));
                } catch (ReflectiveOperationException | LinkageError e) {
                    return false;
                }
            }
            return hierarchy.isSubclassOf(from, to);
        }
    };

    /** The descriptor of the one field called {@code name} the owner's 1.21.1 chain declares with another type and the same static-ness, or null. */
    private String fieldOfOtherType(String owner, String name, String desc, boolean isStatic) {
        Deque<String> todo = new ArrayDeque<>(List.of(owner));
        Set<String> seen = new HashSet<>();
        String found = null;
        while (!todo.isEmpty() && seen.size() < 48) {
            String o = todo.poll();
            if (o == null || !seen.add(o) || o.equals("java/lang/Object")) continue;
            McMembers1201.Members mm = McMembers1201.get(o);
            NativeClasses1201.Info info = mm == null ? NativeClasses1201.info(o) : null;
            Set<String> fields = mm != null ? mm.fields() : info != null ? info.fields() : null;
            if (fields == null) continue;
            for (String key : fields) {
                if (!key.startsWith(name + ":")) continue;
                if (info != null && (info.hidden().contains(key) || info.statics().contains(key) != isStatic)) continue;
                String d = key.substring(name.length() + 1);
                if (d.equals(desc)) return null; // it exists after all
                if (found != null && !found.equals(d)) return null;
                found = d;
            }
            todo.addAll(mm != null ? hierarchy.supers(o) : info.supers());
        }
        return found;
    }

    /** The class does not have the method, whatever it inherits. */
    private boolean methodMissing(String owner, String name, String desc) {
        if (owner.startsWith("[")) return false;
        if (mod.containsKey(owner) && name.equals("<init>")) return false;
        if (name.equals("<init>") || name.equals("<clinit>")) {
            if (mod.containsKey(owner)) return false;
            McMembers1201.Members mm = McMembers1201.get(owner);
            if (mm != null) return !mm.methods().contains(name + desc);
            org.kylebeep.legacyconnector.loader.shim.ShimIndex layer = layerIndex;
            if (layer != null && owner.startsWith("org/kylebeep/legacyconnector/") && layer.get(owner) != null)
                return !layer.get(owner).methods.containsKey(name + desc);
            if (hostName(owner) || hierarchy.knows(owner)) return false;
            NativeClasses1201.Info info = NativeClasses1201.info(owner);
            return info != null && !info.methods().contains(name + desc);
        }
        return resolve(owner, name + desc, true, new HashSet<>()) == Res.MISSING;
    }

    /**
     * The descriptor of the one same-named method (or constructor) of a host class that takes, where the mod's call passes a subtype, a supertype
     * of it (the other parameters and the return type unchanged); null when there is none or more than one.
     */
    private String widenedDesc(MethodInsnNode mi) {
        if (!hostName(mi.owner) || mod.containsKey(mi.owner)) return null;
        Type[] want = Type.getArgumentTypes(mi.desc);
        Type ret = Type.getReturnType(mi.desc);
        Set<String> owners = new LinkedHashSet<>();
        Deque<String> todo = new ArrayDeque<>(List.of(mi.owner));
        while (!todo.isEmpty() && owners.size() < 32) {
            String o = todo.poll();
            if (o == null || !owners.add(o)) continue;
            if (!mi.name.equals("<init>")) todo.addAll(hierarchy.supers(o));
        }
        String found = null;
        for (String o : owners) {
            McMembers1201.Members mm = McMembers1201.get(o);
            if (mm == null) continue;
            for (String key : mm.methods()) {
                if (!key.startsWith(mi.name + "(")) continue;
                String d = key.substring(mi.name.length());
                if (d.equals(mi.desc) || !Type.getReturnType(d).equals(ret)) continue;
                Type[] have = Type.getArgumentTypes(d);
                if (have.length != want.length) continue;
                boolean ok = true;
                for (int i = 0; i < want.length && ok; i++) {
                    if (have[i].equals(want[i])) continue;
                    ok = want[i].getSort() == Type.OBJECT && have[i].getSort() == Type.OBJECT
                            && hierarchy.isSubclassOf(want[i].getInternalName(), have[i].getInternalName());
                }
                if (!ok) continue;
                if (found != null && !found.equals(d)) return null;
                found = d;
            }
        }
        return found;
    }

    private boolean fieldMissing(String owner, String name, String desc) {
        // a mixin's own field that a split-off copy of the mixin reads on the target
        if (owner.startsWith("[") || name.startsWith(org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.SHARED)) return false;
        return resolve(owner, name + ":" + desc, false, new HashSet<>()) == Res.MISSING;
    }

    // ---- rewriting -------------------------------------------------------------------------------------------------------------

    /** The class cannot be stood in for: it extends a class 1.21.1 lacks (a mod class is not given another superclass: code assigns it to the original). */
    final Set<String> unfixable = new TreeSet<>();
    private ClassNode current;
    private boolean terminating;

    /**
     * Replaces what cannot link in {@code node}. Returns 0 when nothing changed, 1 when the class changed but keeps its stack map frames (a stand-in
     * leaves the stack as the original instruction did: arguments popped, the default of the result type pushed), 2 when the frames must be computed
     * again (a stand-in that throws: a constructor call on {@code this} cannot be skipped).
     */
    int apply(ClassNode node) {
        if (!dispatchRestored) {
            dispatchRestored = true;
            restoreDispatch();
        }
        current = node;
        terminating = false;
        if ((node.invisibleAnnotations != null && node.invisibleAnnotations.stream().anyMatch(a -> MIXIN.equals(a.desc)))
                || (node.visibleAnnotations != null && node.visibleAnnotations.stream().anyMatch(a -> MIXIN.equals(a.desc)))) return mixinBodies(node);
        int changes = 0;
        // what the class itself stubs (interfaces, handlers of absent events) has the class as its site: {@code class.<class>}
        Set<String> earlierClasses = new TreeSet<>(stats.missingClasses), earlierMethods = new TreeSet<>(stats.missingMethods), earlierFields = new TreeSet<>(stats.missingFields);
        stats.missingClasses.clear();
        stats.missingMethods.clear();
        stats.missingFields.clear();
        if (missingClass(node.superName)) unfixable.add(node.superName + " (superclass of " + node.name + ")");
        for (Iterator<String> it = node.interfaces.iterator(); it.hasNext(); ) {
            String i = it.next();
            if (missingClass(i)) {
                stats.missingClasses.add(i);
                stats.sites++;
                it.remove(); // the verifier does not check interface assignability, so the class loads without it
                changes++;
            }
        }
        // An event handler whose event class 1.21.1 lacks (Forge's PotionColorCalculationEvent): the event is never posted, and the
        // method's descriptor alone makes getDeclaredMethods (the automatic subscriber, the event bus) throw NoClassDefFoundError for the whole class.
        for (Iterator<MethodNode> it = node.methods.iterator(); it.hasNext(); ) {
            MethodNode m = it.next();
            if (m.visibleAnnotations == null || m.visibleAnnotations.stream().noneMatch(a -> "Lnet/neoforged/bus/api/SubscribeEvent;".equals(a.desc))) continue;
            String bad = null;
            for (Type t : Type.getArgumentTypes(m.desc)) if (missingType(t)) bad = element(t);
            if (bad == null) continue;
            stats.missingClasses.add(bad);
            stats.sites++;
            it.remove();
            changes++;
        }
        if (restoredOn.contains(node.name)) changes++;
        stats.recordSites(node.name + ".<class>", earlierClasses, earlierMethods, earlierFields);
        lazyBodies.clear();
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            // the symbols this method stubs, as its sites (the sets are emptied for the call and the earlier symbols put back: nothing reads them meanwhile)
            Set<String> classes = new TreeSet<>(stats.missingClasses), methods = new TreeSet<>(stats.missingMethods), fields = new TreeSet<>(stats.missingFields);
            stats.missingClasses.clear();
            stats.missingMethods.clear();
            stats.missingFields.clear();
            int c;
            try {
                c = method(m);
            } finally {
                stats.recordSites(node.name + "." + m.name + m.desc, classes, methods, fields);
            }
            if (c > 0) {
                m.maxStack += 3;
                recordHolders(node, m);
            }
            changes += c;
        }
        node.methods.addAll(lazyBodies);
        lazyBodies.clear();
        return changes == 0 ? 0 : terminating ? 2 : 1;
    }

    private boolean dispatchRestored;
    /** The classes {@link #restoreDispatch} gave a method. */
    private final Set<String> restoredOn = new HashSet<>();

    /**
     * Virtual dispatch to a mod's overrides of a method the game no longer has. A mod class calls a method its own class inherited from the game
     * (JourneyMap's {@code Button.renderButton} calls {@code this.renderBg(...)}, 1.19.2 {@code AbstractWidget}'s empty hook) and a subclass of the
     * jar overrides it (the slider buttons draw their knob there). A stand-in at the call site never reached the override. Here the method is put on
     * the topmost class of the jar in the chain instead, with the stand-in as its body (what the call did before: nothing, a default, or the named
     * failure), so the call and a subclass's {@code super} call link and each override runs as it did. Only when the game class above answers
     * "missing" (not unknown) and a call of the jar names the member on a class at or above the overriding one.
     */
    private void restoreDispatch() {
        Map<String, Set<String>> called = new HashMap<>();   // name+desc -> owners of the jar's virtual and super calls
        for (ClassNode n : mod.values()) {
            if (isMixin(n)) continue;
            for (MethodNode m : n.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                    if (in instanceof MethodInsnNode mi && (mi.getOpcode() == INVOKEVIRTUAL || mi.getOpcode() == INVOKESPECIAL)
                            && !mi.name.startsWith("<") && mod.containsKey(mi.owner))
                        called.computeIfAbsent(mi.name + mi.desc, k -> new HashSet<>()).add(mi.owner);
                }
            }
        }
        if (called.isEmpty()) return;
        Set<String> done = new HashSet<>();
        for (ClassNode c : new ArrayList<>(mod.values())) {
            if ((c.access & ACC_INTERFACE) != 0 || isMixin(c)) continue;
            for (MethodNode m : c.methods) {
                if ((m.access & (ACC_STATIC | ACC_PRIVATE | ACC_SYNTHETIC | ACC_BRIDGE)) != 0 || m.name.startsWith("<")) continue;
                String key = m.name + m.desc;
                Set<String> owners = called.get(key);
                if (owners == null) continue;
                // the jar's classes above c, nearest first; the chain must leave the jar into the game
                List<String> above = new ArrayList<>();
                String s = c.superName;
                boolean declared = false;
                while (s != null && mod.containsKey(s) && above.size() < 64) {
                    ClassNode a = mod.get(s);
                    if ((a.access & ACC_INTERFACE) != 0 || isMixin(a)) { declared = true; break; }
                    for (MethodNode x : a.methods) if ((x.name + x.desc).equals(key)) { declared = true; break; }
                    if (declared) break;
                    above.add(s);
                    s = a.superName;
                }
                if (declared || above.isEmpty() || s == null || !hostName(s)) continue;
                // a call on a class at or above c that cannot link: neither that class, its supertypes (the jar's interfaces with their defaults
                // included) nor the game answers it
                boolean reached = false;
                for (String o : above) if (owners.contains(o) && resolve(o, key, true, new HashSet<>()) == Res.MISSING) { reached = true; break; }
                if (!reached) continue;
                String top = above.get(above.size() - 1);
                if (!done.add(top + "." + key)) continue;
                ClassNode t = mod.get(top);
                String sym = top + "." + key;
                Type[] args = Type.getArgumentTypes(m.desc);
                Type r = Type.getReturnType(m.desc);
                MethodNode body = new MethodNode(ACC_PUBLIC, m.name, m.desc, null, m.exceptions == null ? null : m.exceptions.toArray(new String[0]));
                InsnList l = body.instructions;
                l.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
                int slot = 1;
                for (Type a : args) {
                    l.add(new org.objectweb.asm.tree.VarInsnNode(a.getOpcode(ILOAD), slot));
                    slot += a.getSize();
                }
                ClassNode was = current;
                current = t;
                l.add(call(sym, m.desc, true, top, false, true));
                current = was;
                l.add(new InsnNode(r.getOpcode(IRETURN)));
                body.maxLocals = slot;
                body.maxStack = slot + 3;
                t.methods.add(body);
                restoredOn.add(top);
                stats.adapted.add("method " + sym + " put on " + top + " (the game no longer has it) so overrides in the jar, as in "
                        + c.name + ", are reached; its own body is the stand-in");
            }
        }
    }

    /**
     * Classes added to the jar after this soft link was made (the generated {@code @Mod} entry classes): they are the jar's own, never missing. Without this
     * an entry class in a package a native library also uses counted as missing and was written as {@code java.lang.Object}, so FML could not load the
     * mod's main class.
     */
    void track(Iterable<ClassNode> nodes) {
        for (ClassNode n : nodes) mod.putIfAbsent(n.name, n);
        collides = null;
        unloadable.clear();
    }

    private Set<String> collides;
    /** Classes of the jar whose member types named a missing class (written with {@code Object} in its place). */
    final Set<String> retyped = new TreeSet<>();

    /**
     * The view of {@code node} the class file is written from: a missing class left in the types of the class's members (a method parameter, a field) is
     * written as {@code Object}. Reflection over the class ({@code getDeclaredMethods}: FML's automatic subscribers, the event bus) resolves every member
     * type and failed with NoClassDefFoundError for the whole class although the instructions using it had stand-ins. Every class of the jar is written the
     * same way, so calls between them still match. Left alone: mixins (their members name targets), a class whose superclass is missing (it does not load
     * anyway) and the whole jar when two members of one class would end up with the same name and type.
     */
    org.objectweb.asm.ClassVisitor writeView(ClassNode node, org.objectweb.asm.ClassVisitor out) {
        if (isMixin(node) || missingClass(node.superName) || unloadable(node.name)) return out;
        if (collides == null) collides = collisions();
        org.objectweb.asm.commons.Remapper r = retyper();
        Set<String> keep = collides;
        boolean selfKept = keep.contains(node.name);
        if (selfKept) {
            // this class keeps its member types (two members would become one); references into the other classes still follow them
            if (node.innerClasses != null) node.innerClasses.removeIf(ic -> missingClass(ic.name) || (ic.outerName != null && missingClass(ic.outerName)));
            return keepingRemapper(out, r, keep, true);
        }
        boolean any = false;
        for (MethodNode m : node.methods) if (!r.mapMethodDesc(m.desc).equals(m.desc)) any = true;
        for (FieldNode f : node.fields) if (!r.mapDesc(f.desc).equals(f.desc)) any = true;
        if (any) retyped.add(node.name);
        if (node.innerClasses != null) node.innerClasses.removeIf(ic -> missingClass(ic.name) || (ic.outerName != null && missingClass(ic.outerName)));
        return keepingRemapper(out, r, keep, false);
    }

    /** Retypes like {@code ClassRemapper}, but member references to the classes in {@code keep} keep their descriptors (and, when {@code self}, the class's own declarations). */
    private static org.objectweb.asm.ClassVisitor keepingRemapper(org.objectweb.asm.ClassVisitor out, org.objectweb.asm.commons.Remapper r, Set<String> keep, boolean self) {
        return new org.objectweb.asm.commons.ClassRemapper(out, r) {
            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!self) return super.visitMethod(access, name, descriptor, signature, exceptions);
                org.objectweb.asm.MethodVisitor mv = cv.visitMethod(access, name, descriptor, signature, exceptions);
                return mv == null ? null : createMethodRemapper(mv);
            }

            @Override
            public org.objectweb.asm.FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                if (!self) return super.visitField(access, name, descriptor, signature, value);
                return cv.visitField(access, name, descriptor, signature, value);
            }

            @Override
            protected org.objectweb.asm.MethodVisitor createMethodRemapper(org.objectweb.asm.MethodVisitor mv) {
                return new org.objectweb.asm.commons.MethodRemapper(api, mv, remapper) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                        if (keep.contains(owner)) this.mv.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
                        else super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
                    }

                    @Override
                    public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                        if (keep.contains(owner)) this.mv.visitFieldInsn(opcode, owner, name, descriptor);
                        else super.visitFieldInsn(opcode, owner, name, descriptor);
                    }
                };
            }
        };
    }

    private org.objectweb.asm.commons.Remapper retyper() {
        return new org.objectweb.asm.commons.Remapper() {
            @Override
            public String map(String internalName) {
                return missingClass(internalName) ? "java/lang/Object" : internalName;
            }
        };
    }

    /**
     * Classes of the jar that keep their member types: two of their members would end up with the same name and type; mixins and classes that are not
     * retyped at all (a missing superclass, unloadable) too, so references into them keep matching. A subclass overriding a kept method keeps it too.
     */
    private Set<String> collisions() {
        org.objectweb.asm.commons.Remapper r = retyper();
        Set<String> out = new HashSet<>();
        for (ClassNode n : mod.values()) {
            if (isMixin(n) || missingClass(n.superName) || unloadable(n.name)) {
                out.add(n.name);
                continue;
            }
            Set<String> seen = new HashSet<>();
            boolean clash = false;
            for (MethodNode m : n.methods) if (!seen.add(m.name + r.mapMethodDesc(m.desc))) clash = true;
            seen.clear();
            for (FieldNode f : n.fields) if (!seen.add(f.name + ":" + r.mapDesc(f.desc))) clash = true;
            if (clash) out.add(n.name);
        }
        // overrides must keep matching: a class of the jar below or above a kept class keeps its types as well
        boolean grew = true;
        while (grew) {
            grew = false;
            for (ClassNode n : mod.values()) {
                if (out.contains(n.name)) continue;
                boolean linked = n.superName != null && out.contains(n.superName);
                if (!linked && n.interfaces != null) for (String i : n.interfaces) linked |= out.contains(i);
                if (linked) {
                    out.add(n.name);
                    grew = true;
                }
            }
        }
        return out;
    }

    private static boolean isMixin(ClassNode node) {
        return (node.invisibleAnnotations != null && node.invisibleAnnotations.stream().anyMatch(a -> MIXIN.equals(a.desc)))
                || (node.visibleAnnotations != null && node.visibleAnnotations.stream().anyMatch(a -> MIXIN.equals(a.desc)));
    }

    /** The symbols of the stand-ins in each method ({@code name+desc}) of {@code owner} (applied already), whatever their treatment. */
    Map<String, Set<String>> standInsIn(String owner) {
        Map<String, Set<String>> out = new java.util.TreeMap<>();
        String prefix = owner + ".";
        for (var e : holders.entrySet()) {
            // a nested class's methods are keyed by its own name: "Outer$Inner.m" does not start with "Outer."
            if (e.getKey().startsWith(prefix) && !e.getValue().isEmpty()) out.put(e.getKey().substring(prefix.length()), e.getValue());
        }
        return out;
    }

    /** Methods that hold stand-ins ({@code class.name+desc} to the symbols), for the load-path analysis ({@link LoadPath1201}). */
    final Map<String, Set<String>> holders = new HashMap<>();

    private void recordHolders(ClassNode node, MethodNode m) {
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (!(in instanceof MethodInsnNode mi) || !mi.owner.equals(RUNTIME) || !(in.getPrevious() instanceof LdcInsnNode l) || !(l.cst instanceof String sym)) continue;
            int at = sym.indexOf(" @ ");
            holders.computeIfAbsent(node.name + "." + m.name + m.desc, k -> new TreeSet<>()).add(at < 0 ? sym : sym.substring(0, at));
        }
    }

    /**
     * A mixin class keeps its shape (its annotations, shadows and accessors are Mixin's business), but its handler and helper bodies are merged into a vanilla
     * class and call 1.21.1 members like any mod code: a call that does not link there (a packet getter that changed its return type) throws NoSuchMethodError
     * on every use of the handler, and in a handler of the client's packet listener that closes the game. Those bodies get the same stand-ins as the mod's
     * other classes, and the symbols are kept apart for the report note ("Mixin warning").
     */
    private static final Set<String> MIXIN_INJECTORS = Set.of(
            "Lorg/spongepowered/asm/mixin/injection/Inject;",
            "Lorg/spongepowered/asm/mixin/injection/Redirect;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyArg;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;",
            "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;",
            "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;",
            "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;",
            "Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;",
            "Lcom/llamalad7/mixinextras/injector/v2/WrapWithCondition;");

    private static boolean isMixinInjector(MethodNode m) {
        if (m.visibleAnnotations != null) {
            for (AnnotationNode a : m.visibleAnnotations) if (MIXIN_INJECTORS.contains(a.desc)) return true;
        }
        if (m.invisibleAnnotations != null) {
            for (AnnotationNode a : m.invisibleAnnotations) if (MIXIN_INJECTORS.contains(a.desc)) return true;
        }
        return false;
    }

    private static boolean hasThrowingStandIn(MethodNode m) {
        if (m.instructions == null) return false;
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (in instanceof MethodInsnNode mi && mi.owner.equals(RUNTIME)
                    && (mi.name.equals("fail") || mi.name.equals("unresolved"))) {
                return true;
            }
        }
        return false;
    }

    private int mixinBodies(ClassNode node) {
        Set<String> classes = new TreeSet<>(stats.missingClasses), methods = new TreeSet<>(stats.missingMethods), fields = new TreeSet<>(stats.missingFields);
        stats.missingClasses.clear();
        stats.missingMethods.clear();
        stats.missingFields.clear();
        int changes = 0;
        List<MethodNode> brokenInjectors = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            int c = method(m);
            if (c > 0) {
                m.maxStack += 3;
                if (isMixinInjector(m) && hasThrowingStandIn(m)) {
                    // A mixin injector whose body now throws SoftLinkException would crash or disconnect the host every time
                    // the target vanilla method runs (e.g. ChunkMap$TrackedEntity.updatePlayer on player join). Drop the
                    // broken injector while keeping the missing symbols in mixinSymbols for the report.
                    brokenInjectors.add(m);
                }
            }
            changes += c;
        }
        changes += MixinStaticInit1201.contain(node);
        if (!brokenInjectors.isEmpty()) node.methods.removeAll(brokenInjectors);
        changes += LibraryHookGuard1201.contain(node);
        changes += RedirectedNew1201.contain(node);
        for (String c : stats.missingClasses) stats.mixinSymbols.add("class " + c);
        for (String x : stats.missingMethods) stats.mixinSymbols.add("method " + x);
        for (String f : stats.missingFields) stats.mixinSymbols.add("field " + f);
        stats.missingClasses.addAll(classes);
        stats.missingMethods.addAll(methods);
        stats.missingFields.addAll(fields);
        return changes == 0 ? 0 : terminating ? 2 : 1;
    }

    private int method(MethodNode m) {
        int changes = 0;
        for (Iterator<TryCatchBlockNode> it = m.tryCatchBlocks.iterator(); it.hasNext(); ) {
            TryCatchBlockNode t = it.next();
            if (t.type != null && missingClass(t.type)) {
                stats.missingClasses.add(t.type);
                stats.sites++;
                it.remove();
                changes++;
            }
        }
        AbstractInsnNode[] all = m.instructions.toArray();
        List<AbstractInsnNode> newsToNull = new ArrayList<>();
        for (int idx = 0; idx < all.length; idx++) {
            AbstractInsnNode in = all[idx];
            InsnList repl = null;
            if (in instanceof MethodInsnNode mi) {
                String bad = missingClass(mi.owner) ? mi.owner : missingIn(mi.desc);
                String sym = mi.owner + "." + mi.name + mi.desc;
                boolean ctor = mi.name.equals("<init>") && mi.getOpcode() == INVOKESPECIAL;
                boolean selfCtor = ctor && (mi.owner.equals(current.superName) || mi.owner.equals(current.name));
                boolean gone = false;
                if (bad != null) {
                    stats.missingClasses.add(bad);
                    gone = true;
                } else if (hostOrMod(mi.owner) && methodMissing(mi.owner, mi.name, mi.desc)) {
                    String scalaThree = mod.containsKey(mi.owner) ? null : ScalaThreeCalls1201.apply(m, mi, adapterLookup);
                    String widened = scalaThree != null ? null : widenedDesc(mi);
                    CallAdapter1201.Plan plan = scalaThree == null && widened == null && !mod.containsKey(mi.owner) && !mi.name.equals("<clinit>")
                            ? CallAdapter1201.plan(mi, adapterLookup) : null;
                    if (scalaThree != null) {
                        // a Scala 2.13 caller of a library that Scala 3 compiled (ScalaThreeCalls1201)
                        stats.adapted.add("method " + sym + " (" + scalaThree + ")");
                        stats.sites++;
                        changes++;
                    } else if (widened != null) {
                        // 1.21.1 declares a supertype where 1.20.1 had the subtype (ResourceManager -> ResourceProvider): the same call links
                        mi.desc = widened;
                        stats.sites++;
                        changes++;
                    } else if (plan != null) {
                        // the method that took its place: arguments and result converted where it stands (CallAdapter1201)
                        CallAdapter1201.apply(m, mi, plan);
                        stats.adapted.add("method " + sym + " -> " + mi.name + plan.desc() + " (" + plan.change() + ")");
                        if (plan.ret() == CallAdapter1201.Conv.FALSE_RESULT) {
                            stats.losses.add(current.name + "." + m.name + m.desc + " calls " + sym + ", which 1.21.1 answers with nothing: the call answers false"
                                    + " (a branch on that answer may differ from 1.20.1)");
                        }
                        stats.sites++;
                        changes++;
                    } else {
                        stats.missingMethods.add(sym);
                        gone = true;
                    }
                }
                if (gone) {
                    // a constructor of a class that exists: the new object stays uninitialized unless its NEW goes too (a null takes its place)
                    AbstractInsnNode pairedNew = ctor && !selfCtor && !missingClass(mi.owner) ? matchingNew(all, idx) : null;
                    if (selfCtor || (ctor && !missingClass(mi.owner) && pairedNew == null)) repl = terminate(sym);
                    else {
                        repl = call(sym, mi.desc, mi.getOpcode() != INVOKESTATIC, mi.owner, construction(m), bad == null);
                        if (pairedNew != null) newsToNull.add(pairedNew);
                    }
                }
            } else if (in instanceof FieldInsnNode fi) {
                boolean cls = missingClass(fi.owner) || missingType(Type.getType(fi.desc));
                if (cls) stats.missingClasses.add(missingClass(fi.owner) ? fi.owner : element(Type.getType(fi.desc)));
                if (!cls && hostOrMod(fi.owner) && !mod.containsKey(fi.owner) && fieldMissing(fi.owner, fi.name, fi.desc)) {
                    boolean read = fi.getOpcode() == GETFIELD || fi.getOpcode() == GETSTATIC;
                    boolean isStatic = fi.getOpcode() == GETSTATIC || fi.getOpcode() == PUTSTATIC;
                    String nd = fieldOfOtherType(fi.owner, fi.name, fi.desc, isStatic);
                    CallAdapter1201.Conv conv = nd == null ? null : CallAdapter1201.fieldConv(Type.getType(fi.desc), Type.getType(nd), read, adapterLookup);
                    if (conv != null) {
                        String sym = fi.owner + "." + fi.name + ":" + fi.desc;
                        Type old = Type.getType(fi.desc);
                        CallAdapter1201.applyField(m, fi, nd, conv, read && conv == CallAdapter1201.Conv.UNWRAP_HOLDER
                                ? CallAdapter1201.readAs(old, NativeClasses1201.holds(fi.owner, fi.name), adapterLookup) : old);
                        stats.adapted.add("field " + sym + " -> " + nd + " (" + conv.name().toLowerCase(java.util.Locale.ROOT) + ")");
                        stats.sites++;
                        changes++;
                        continue;
                    }
                }
                if (cls || (hostOrMod(fi.owner) && fieldMissing(fi.owner, fi.name, fi.desc))) {
                    if (!cls) {
                        String sym = fi.owner + "." + fi.name + ":" + fi.desc;
                        stats.missingFields.add(sym);
                        (fi.getOpcode() == PUTFIELD || fi.getOpcode() == PUTSTATIC ? stats.writtenFields : stats.readFields).add(sym);
                    }
                    repl = !cls && writtenByMod.contains(fi.owner + "." + fi.name + ":" + fi.desc) ? storedField(fi) : field(fi, current == null ? "?" : current.name);
                }
            } else if (in instanceof TypeInsnNode ti && missingClass(Type.getObjectType(ti.desc).getSort() == Type.ARRAY
                    ? element(Type.getObjectType(ti.desc)) : ti.desc)) {
                String c = Type.getObjectType(ti.desc).getSort() == Type.ARRAY ? element(Type.getObjectType(ti.desc)) : ti.desc;
                stats.missingClasses.add(c);
                repl = new InsnList();
                switch (ti.getOpcode()) {
                    case INSTANCEOF -> {
                        repl.add(new InsnNode(POP));
                        repl.add(new InsnNode(ICONST_0));
                    }
                    case NEW -> {
                        failCall(repl, c);
                        repl.add(new InsnNode(ACONST_NULL));
                    }
                    default -> { // CHECKCAST, ANEWARRAY (one operand popped, a null left in its place)
                        failCall(repl, c);
                        repl.add(new InsnNode(POP));
                        repl.add(new InsnNode(ACONST_NULL));
                    }
                }
            } else if (in instanceof MultiANewArrayInsnNode ma && missingType(Type.getType(ma.desc))) {
                String c = element(Type.getType(ma.desc));
                stats.missingClasses.add(c);
                repl = new InsnList();
                failCall(repl, c);
                for (int i = 0; i < ma.dims; i++) repl.add(new InsnNode(POP));
                repl.add(new InsnNode(ACONST_NULL));
            } else if (in instanceof LdcInsnNode l && l.cst instanceof Type t && t.getSort() != Type.METHOD && missingType(t)) {
                stats.missingClasses.add(element(t));
                repl = new InsnList();
                failCall(repl, element(t));
                repl.add(new InsnNode(ACONST_NULL));
            } else if (in instanceof InvokeDynamicInsnNode indy) {
                String bad = badHandle(indy);
                if (bad != null && lazyLambda(indy, bad)) {
                    stats.sites++;
                    changes++;
                } else if (bad != null) repl = call(bad, indy.desc, false);
            }
            if (repl != null) {
                m.instructions.insert(in, repl);
                m.instructions.remove(in);
                stats.sites++;
                changes++;
            }
        }
        for (AbstractInsnNode n : newsToNull) {
            if (!m.instructions.contains(n)) continue; // already replaced because its class is missing
            InsnList l = new InsnList();
            failCall(l, ((TypeInsnNode) n).desc);
            l.add(new InsnNode(ACONST_NULL));
            m.instructions.insert(n, l);
            m.instructions.remove(n);
        }
        return changes;
    }

    /** The NEW of the object a constructor call at {@code at} initializes (nested {@code new}s are skipped), or null. */
    private static AbstractInsnNode matchingNew(AbstractInsnNode[] all, int at) {
        String owner = ((MethodInsnNode) all[at]).owner;
        int depth = 0;
        for (int i = at - 1; i >= 0; i--) {
            AbstractInsnNode p = all[i];
            if (p instanceof MethodInsnNode pm && pm.getOpcode() == INVOKESPECIAL && pm.name.equals("<init>")) depth++;
            else if (p.getOpcode() == NEW) {
                if (depth == 0) return ((TypeInsnNode) p).desc.equals(owner) ? p : null;
                depth--;
            }
        }
        return null;
    }

    private boolean hostOrMod(String owner) {
        if (owner.startsWith("[")) return false;
        if (mod.containsKey(owner) || McMembers1201.hasClass(owner)) return true;
        // a layer class the offline check indexed with its members (layerIndex)
        org.kylebeep.legacyconnector.loader.shim.ShimIndex layer = layerIndex;
        if (layer != null && owner.startsWith("org/kylebeep/legacyconnector/") && layer.get(owner) != null) return true;
        // a class of an installed native library (methods are judged against its jar; fields stay unknown, see resolveNative)
        return !hostName(owner) && !owner.startsWith("java/") && !hierarchy.knows(owner) && NativeClasses1201.info(owner) != null;
    }

    /** Stand-in lambda bodies made by {@link #lazyLambda} for the class being changed, added after its methods were walked. */
    private final List<MethodNode> lazyBodies = new ArrayList<>();

    /**
     * A lambda or method reference whose target is missing ({@code VenomEffect::new} when {@code VenomEffect} cannot load) is still created; only calling
     * it throws. Registries hold such suppliers in static initialisers ({@code EFFECTS.register("venom", VenomEffect::new)}): throwing where the lambda is
     * made failed the whole class initialiser, so every other entry of that class was lost too, while a supplier that throws when the registry calls it
     * loses only its own entry. Only for {@code LambdaMetafactory} sites whose captured values and interface types all exist; the target becomes a
     * synthetic static method of this class that fails like any stand-in. Returns false when the site is left to the plain stand-in.
     */
    private boolean lazyLambda(InvokeDynamicInsnNode indy, String symbol) {
        if (current == null || !"java/lang/invoke/LambdaMetafactory".equals(indy.bsm.getOwner()) || indy.bsmArgs.length < 3) return false;
        if (!(indy.bsmArgs[0] instanceof Type sam) || !(indy.bsmArgs[1] instanceof Handle) || !(indy.bsmArgs[2] instanceof Type inst)) return false;
        if (missingIn(indy.desc) != null || missingIn(sam.getDescriptor()) != null) return false;
        for (int i = 3; i < indy.bsmArgs.length; i++) if (indy.bsmArgs[i] instanceof Type t && t.getSort() == Type.METHOD && missingIn(t.getDescriptor()) != null) return false;
        org.objectweb.asm.commons.Remapper r = retyper();
        Type instType = Type.getMethodType(r.mapMethodDesc(inst.getDescriptor()));
        List<Type> params = new ArrayList<>(List.of(Type.getArgumentTypes(indy.desc)));
        params.addAll(List.of(instType.getArgumentTypes()));
        Type ret = instType.getReturnType();
        String desc = Type.getMethodDescriptor(ret, params.toArray(Type[]::new));
        MethodNode body = new MethodNode(ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC, "lc$softLink$" + lazyBodies.size(), desc, null, null);
        failCall(body.instructions, symbol);
        switch (ret.getSort()) {
            case Type.VOID -> body.instructions.add(new InsnNode(RETURN));
            case Type.LONG -> { body.instructions.add(new InsnNode(LCONST_0)); body.instructions.add(new InsnNode(LRETURN)); }
            case Type.FLOAT -> { body.instructions.add(new InsnNode(FCONST_0)); body.instructions.add(new InsnNode(FRETURN)); }
            case Type.DOUBLE -> { body.instructions.add(new InsnNode(DCONST_0)); body.instructions.add(new InsnNode(DRETURN)); }
            case Type.ARRAY, Type.OBJECT -> { body.instructions.add(new InsnNode(ACONST_NULL)); body.instructions.add(new InsnNode(ARETURN)); }
            default -> { body.instructions.add(new InsnNode(ICONST_0)); body.instructions.add(new InsnNode(IRETURN)); }
        }
        body.maxStack = 2;
        body.maxLocals = Type.getArgumentsAndReturnSizes(desc) >> 2;
        lazyBodies.add(body);
        boolean itf = (current.access & ACC_INTERFACE) != 0;
        indy.bsmArgs[1] = new Handle(H_INVOKESTATIC, current.name, body.name, desc, itf);
        indy.bsmArgs[2] = instType;
        return true;
    }

    private String badHandle(InvokeDynamicInsnNode indy) {
        String bad = missingIn(indy.desc);
        if (bad != null) {
            stats.missingClasses.add(bad);
            return bad;
        }
        for (Object arg : indy.bsmArgs) {
            if (arg instanceof Handle h) {
                if (missingClass(h.getOwner())) {
                    stats.missingClasses.add(h.getOwner());
                    return h.getOwner();
                }
                String hb = missingIn(h.getDesc().startsWith("(") ? h.getDesc() : "()" + h.getDesc());
                if (hb != null) {
                    stats.missingClasses.add(hb);
                    return hb;
                }
                if (!hostOrMod(h.getOwner())) continue;
                boolean isField = h.getTag() <= H_PUTSTATIC;
                boolean gone = isField ? fieldMissing(h.getOwner(), h.getName(), h.getDesc())
                        : methodMissing(h.getOwner(), h.getName(), h.getDesc());
                if (gone) {
                    (isField ? stats.missingFields : stats.missingMethods).add(h.getOwner() + "." + h.getName() + (isField ? ":" : "") + h.getDesc());
                    if (isField) {
                        boolean put = h.getTag() == org.objectweb.asm.Opcodes.H_PUTFIELD || h.getTag() == org.objectweb.asm.Opcodes.H_PUTSTATIC;
                        (put ? stats.writtenFields : stats.readFields).add(h.getOwner() + "." + h.getName() + ":" + h.getDesc());
                    }
                    return h.getOwner() + "." + h.getName() + h.getDesc();
                }
            }
        }
        return null;
    }

    /** {@code SoftLink1201Runtime.fail(symbol)}: logs the symbol once and throws (the verifier does not know it never returns, so the stack stays valid). */
    private static void failCall(InsnList l, String symbol) {
        l.add(new LdcInsnNode(symbol));
        l.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "fail", "(Ljava/lang/String;)V", false));
    }

    /** Stand-in for a call: throws when executed; the arguments (and receiver) are popped and the default of the result type left, as after the real call. */
    private InsnList call(String symbol, String desc, boolean receiver) {
        return call(symbol, desc, receiver, null, false, false);
    }

    /** Copies the per-treatment counts into {@link Stats}; called once after the last class. */
    void finishStats() {
        stats.treatments.putAll(treatments);
        for (var e : treatedSymbols.entrySet()) stats.treatedExamples.put(e.getKey(), e.getValue().stream().limit(5).toList());
    }

    /** The code of a method that runs while the mod constructs itself or registers its content. */
    private static boolean construction(MethodNode m) {
        return m.name.equals("<init>") || m.name.equals("<clinit>") || m.name.startsWith("lambda$static$") || m.name.startsWith("lambda$new$");
    }

    /** {@code target} is the receiver's class or one of its supertypes (builder-style setters answer the receiver). */
    private boolean assignable(String owner, String target, Set<String> seen) {
        if (owner.equals(target) || target.equals("java/lang/Object")) return true;
        if (!seen.add(owner)) return false;
        for (String s : hierarchy.supers(owner)) if (assignable(s, target, seen)) return true;
        return false;
    }

    /**
     * Stand-in for a call. Policy: a fluent method (non-static, returns the receiver's class or a supertype of it) logs once and RETURNS THE
     * RECEIVER; a method with a void or primitive result called while the mod constructs or registers ({@code construction}) logs once and does
     * nothing; every other call throws when executed. Arguments (and the receiver, unless it is the result) are popped and the default of the
     * result type is left, as after the real call.
     */
    private InsnList call(String symbol, String desc, boolean receiver, String owner, boolean construction, boolean classExists) {
        InsnList l = new InsnList();
        Type r = Type.getReturnType(desc);
        String name = symbol.substring(symbol.indexOf('.') + 1, symbol.indexOf('(') < 0 ? symbol.length() : symbol.indexOf('('));
        // a method the game removed whose super calls a table row answers with its old body (1.19.2 AbstractWidget.renderBg, an empty hook): a virtual
        // call without an override in the jar did exactly that before 1.21.1, so it gets the same body and is not reported
        Mc1201Tables.Call known = receiver && classExists && owner != null && tables != null ? tables.specialRuleFor(name, desc) : null;
        if (known != null && known.helperDesc() == null && assignable(owner, known.owner(), new HashSet<>())) {
            stat(symbol + " @ " + (current == null ? "?" : current.name), "known");
            stats.missingMethods.remove(symbol);   // linked to that body: not a gap of the mod
            stats.adapted.add("method " + symbol + " -> " + known.helper() + "." + known.helperName() + " (the body of its super-call row)");
            l.add(new MethodInsnNode(INVOKESTATIC, known.helper(), known.helperName(), "(L" + known.owner() + ";" + desc.substring(1), false));
            return l;
        }
        boolean fluent = receiver && classExists && owner != null && r.getSort() == Type.OBJECT && !owner.startsWith("[")
                && assignable(owner, r.getInternalName(), new HashSet<>());
        SoftShape1201.Decision d = SoftShape1201.decide(name, desc, fluent, construction, classExists);
        String site = symbol + " @ " + (current == null ? "?" : current.name);
        switch (d.treatment()) {
            case FLUENT -> stat(site, "fluent");
            case NOOP -> stat(site, "noop");
            case DEFAULT -> stat(site, "default");
            default -> stat(site, "throw");
        }
        switch (d.treatment()) {
            case FLUENT -> runtimeCall(l, "note", symbol);
            case NOOP -> runtimeCall(l, "noop", site);
            case DEFAULT -> runtimeCall(l, "defaulted", site);
            default -> runtimeCall(l, "fail", site);
        }
        Type[] args = Type.getArgumentTypes(desc);
        for (int i = args.length - 1; i >= 0; i--) l.add(new InsnNode(args[i].getSize() == 2 ? POP2 : POP));
        if (d.treatment() == SoftShape1201.Treatment.FLUENT) return l; // the receiver stays on the stack as the result
        if (receiver) l.add(new InsnNode(POP));
        if (r.getSort() == Type.VOID) return l;
        if (d.treatment() == SoftShape1201.Treatment.DEFAULT) pushAnswer(l, d.answer(), r);
        else l.add(defaultValue(r));
        return l;
    }

    /** How many stand-ins each treatment got (the report line and the unit tests). */
    final Map<String, Integer> treatments = new java.util.TreeMap<>();
    /** Per treatment: the first symbols, for the report. */
    final Map<String, Set<String>> treatedSymbols = new java.util.TreeMap<>();

    private void stat(String site, String kind) {
        String symbol = site.substring(0, site.indexOf(" @ "));
        if (treatedSymbols.computeIfAbsent(kind, k -> new TreeSet<>()).add(symbol)) treatments.merge(kind, 1, Integer::sum);
    }

    private static void runtimeCall(InsnList l, String method, String arg) {
        l.add(new LdcInsnNode(arg));
        l.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, method, "(Ljava/lang/String;)V", false));
    }

    private static void pushAnswer(InsnList l, SoftShape1201.Answer a, Type r) {
        String list = "()Ljava/util/List;";
        switch (a) {
            case LIST -> l.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "emptyList", "()Ljava/util/List;", false));
            case SET -> l.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "emptySet", "()Ljava/util/Set;", false));
            case MAP -> l.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "emptyMap", "()Ljava/util/Map;", false));
            case OPTIONAL -> l.add(new MethodInsnNode(INVOKESTATIC, "java/util/Optional", "empty", "()Ljava/util/Optional;", false));
            case STREAM -> l.add(new MethodInsnNode(INVOKESTATIC, "java/util/stream/Stream", "empty", "()Ljava/util/stream/Stream;", true));
            case ITERATOR -> l.add(new MethodInsnNode(INVOKESTATIC, "java/util/Collections", "emptyIterator", "()Ljava/util/Iterator;", false));
            case EMPTY_STRING -> l.add(new LdcInsnNode(""));
            default -> l.add(defaultValue(r));
        }
    }

    /** {@code throw SoftLink1201Runtime.unresolved(symbol)}: for a constructor call on {@code this}, which cannot be skipped. */
    private InsnList terminate(String symbol) {
        terminating = true;
        InsnList l = new InsnList();
        l.add(new LdcInsnNode(symbol));
        l.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "unresolved", "(Ljava/lang/String;)Ljava/lang/UnsupportedOperationException;", false));
        l.add(new InsnNode(ATHROW));
        return l;
    }

    /**
     * A missing field the mod writes: kept per receiver in the runtime's side store ({@code SoftLink1201Runtime.fieldGet*}/{@code fieldSet*}), so a
     * read gives what the mod wrote on that object (a static field: one slot), and before any write the default {@link #field} would give. Another
     * class's reads of the field are rewritten the same way, so they see the value too.
     */
    private static InsnList storedField(FieldInsnNode fi) {
        InsnList l = new InsnList();
        Type t = Type.getType(fi.desc);
        String sym = fi.owner + "." + fi.name + ":" + fi.desc;
        boolean ref = t.getSort() == Type.OBJECT || t.getSort() == Type.ARRAY;
        String letter = switch (t.getSort()) {
            case Type.LONG -> "J";
            case Type.FLOAT -> "F";
            case Type.DOUBLE -> "D";
            case Type.OBJECT, Type.ARRAY -> "L";
            default -> "I";
        };
        String value = ref ? "Ljava/lang/Object;" : letter;
        switch (fi.getOpcode()) {
            case GETSTATIC, GETFIELD -> {
                if (fi.getOpcode() == GETSTATIC) l.add(new InsnNode(ACONST_NULL));
                l.add(new LdcInsnNode(sym));
                if (ref) {
                    readDefault(l, fi, t);
                    l.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "fieldGetL", "(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;", false));
                    l.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, t.getSort() == Type.ARRAY ? t.getDescriptor() : t.getInternalName()));
                } else {
                    l.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "fieldGet" + letter, "(Ljava/lang/Object;Ljava/lang/String;)" + letter, false));
                }
            }
            default -> {
                if (fi.getOpcode() == PUTSTATIC) {
                    // the static slot's receiver (null) goes under the value
                    l.add(new InsnNode(ACONST_NULL));
                    if (t.getSize() == 2) {
                        l.add(new InsnNode(DUP_X2));
                        l.add(new InsnNode(POP));
                    } else {
                        l.add(new InsnNode(SWAP));
                    }
                }
                l.add(new LdcInsnNode(sym));
                l.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "fieldSet" + letter, "(Ljava/lang/Object;" + value + "Ljava/lang/String;)V", false));
            }
        }
        return l;
    }

    /** A missing field: a read leaves the default value (an array: an empty one), a write is dropped (receiver and value popped). */
    private static InsnList field(FieldInsnNode fi, String from) {
        InsnList l = new InsnList();
        if (fi.getOpcode() == GETSTATIC || fi.getOpcode() == GETFIELD) {
            // counted and named once: the default the mod goes on with is no answer of the game
            l.add(new LdcInsnNode(fi.owner + "." + fi.name + ":" + fi.desc + " @ " + from));
            l.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "fieldDefaulted", "(Ljava/lang/String;)V", false));
        }
        Type t = Type.getType(fi.desc);
        int size = t.getSize();
        switch (fi.getOpcode()) {
            case GETSTATIC -> readDefault(l, fi, t);
            case GETFIELD -> {
                l.add(new InsnNode(POP));
                readDefault(l, fi, t);
            }
            case PUTSTATIC -> l.add(new InsnNode(size == 2 ? POP2 : POP));
            default -> {
                l.add(new InsnNode(size == 2 ? POP2 : POP));
                l.add(new InsnNode(POP));
            }
        }
        return l;
    }

    /**
     * The value a read of a missing field leaves: the type's default, except for a tag key. A missing tag constant (a vanilla one 1.21.1 dropped, or one of a
     * library class whose native build renamed its tag holder) becomes a key that matches nothing ({@code TagStandIns1201.missingTag}), not a null the
     * mod passes to {@code ItemStack.is(TagKey)}, which throws.
     */
    private static void readDefault(InsnList l, FieldInsnNode fi, Type t) {
        if (t.getSort() == Type.ARRAY) {
            // an empty array, not null: the mod's loops, length checks and Arrays.fill (1.18.2's ToastComponent.visible array, a List since 1.20)
            // run on nothing instead of throwing
            l.add(new InsnNode(ICONST_0));
            Type element = Type.getType(t.getDescriptor().substring(1));
            l.add(switch (element.getSort()) {
                case Type.BOOLEAN -> new org.objectweb.asm.tree.IntInsnNode(NEWARRAY, T_BOOLEAN);
                case Type.CHAR -> new org.objectweb.asm.tree.IntInsnNode(NEWARRAY, T_CHAR);
                case Type.BYTE -> new org.objectweb.asm.tree.IntInsnNode(NEWARRAY, T_BYTE);
                case Type.SHORT -> new org.objectweb.asm.tree.IntInsnNode(NEWARRAY, T_SHORT);
                case Type.INT -> new org.objectweb.asm.tree.IntInsnNode(NEWARRAY, T_INT);
                case Type.FLOAT -> new org.objectweb.asm.tree.IntInsnNode(NEWARRAY, T_FLOAT);
                case Type.LONG -> new org.objectweb.asm.tree.IntInsnNode(NEWARRAY, T_LONG);
                case Type.DOUBLE -> new org.objectweb.asm.tree.IntInsnNode(NEWARRAY, T_DOUBLE);
                default -> new org.objectweb.asm.tree.TypeInsnNode(ANEWARRAY, element.getSort() == Type.ARRAY ? element.getDescriptor() : element.getInternalName());
            });
            return;
        }
        String codec = switch (fi.desc) {
            case "Lcom/mojang/serialization/Codec;" -> "codec";
            case "Lcom/mojang/serialization/MapCodec;" -> "mapCodec";
            case "Lnet/minecraft/network/codec/StreamCodec;" -> "streamCodec";
            default -> null;
        };
        if (codec != null && fi.getOpcode() == GETSTATIC) {
            // not null: the mod's own codec is built from it while its class initializes
            l.add(new LdcInsnNode(fi.owner + "." + fi.name));
            l.add(new MethodInsnNode(INVOKESTATIC, Mc1201Tables.HELPER_PACKAGE + "MissingCodecs1201", codec, "(Ljava/lang/String;)" + fi.desc, false));
            return;
        }
        if (!fi.desc.equals("Lnet/minecraft/tags/TagKey;")) {
            l.add(defaultValue(t));
            return;
        }
        l.add(new LdcInsnNode(fi.owner));
        l.add(new LdcInsnNode(fi.name));
        l.add(new MethodInsnNode(INVOKESTATIC, Mc1201Tables.HELPER_PACKAGE + "TagStandIns1201", "missingTag",
                "(Ljava/lang/String;Ljava/lang/String;)Lnet/minecraft/tags/TagKey;", false));
    }

    private static AbstractInsnNode defaultValue(Type t) {
        return switch (t.getSort()) {
            case Type.LONG -> new InsnNode(LCONST_0);
            case Type.FLOAT -> new InsnNode(FCONST_0);
            case Type.DOUBLE -> new InsnNode(DCONST_0);
            case Type.OBJECT, Type.ARRAY -> new InsnNode(ACONST_NULL);
            default -> new InsnNode(ICONST_0);
        };
    }
}
