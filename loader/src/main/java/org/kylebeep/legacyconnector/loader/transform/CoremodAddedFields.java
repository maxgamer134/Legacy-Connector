package org.kylebeep.legacyconnector.loader.transform;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.NotchNames;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.kylebeep.legacyconnector.loader.shim.ShimIndexGenerator;
import org.kylebeep.legacyconnector.loader.synth.LegacyHierarchyData;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * The instance fields legacy coremods' transformers add to Minecraft's classes ({@link CoremodHookDiscovery#additions}), and the one place their state lives
 * at run time. On LaunchWrapper such a field was a real field of the game object; here the game object is a 1.21 object (or a shim view of one) that has
 * no such field, so every way legacy code reaches it goes to the run time's per-object state ({@code CoremodFields} over {@code CoremodState}, keyed by the
 * game object behind a view, under {@code <SimpleClass>.<field>}):
 * <ul>
 * <li>accessors a coremod added along with an interface ({@link CoremodAdditionMixins}, generated mixins);</li>
 * <li>direct {@code getfield}/{@code putfield} in any class of the set (a hook class reading the field its own transformer added, a method whose body the
 * transformer rewrote to read it): rewritten here before translation, by the field's owner as the transformer named it, also through a subclass of the
 * game class, whether its superclasses are in the same jar, in another jar of the set or Minecraft's own ({@link #rewrite});</li>
 * <li>reflection ({@code Class.getDeclaredField}, {@code ReflectionHelper.findField}, then {@code Field.get/set...}): the run time answers with a stand-in
 * field from the list the hook scan writes ({@code coremod-structure-<mc>.txt}, with each field's initialiser as a sixth column, {@link #initializers}).</li>
 * </ul>
 * A field the transformer initialises in a constructor it patched ({@code this.f = new ArrayList()}, {@code this.f = 50}) reads as that value until written
 * (the run time creates it on the first read). Everything is keyed by the transformer's output (class, field name, descriptor), never by mod.
 */
public final class CoremodAddedFields {
    /** The run time's class: same static signatures as {@code CoremodState}, plus initialisers and reflection. */
    static final String FIELDS = "org/kylebeep/legacyconnector/v1_7_10/bridge/CoremodFields";

    /** One added instance field: owner (SRG class name), name, descriptor, initialiser ("" none, {@code new:<class>}, {@code =<value>}). */
    public record Added(String owner, String name, String desc, String init) {
        /** The state key: {@code <simple class name>.<field>} (as {@link CoremodAdditionMixins} writes it). */
        public String key() {
            return CoremodAddedFields.key(owner, name);
        }
    }

    /** Per Minecraft version: the change list the fields were computed from, and owner -> (name:desc -> field). */
    private record Cached(List<CoremodHookScan.Change> from, Map<String, Map<String, Added>> fields) {}

    private static final Map<String, Cached> CACHE = new ConcurrentHashMap<>();

    private CoremodAddedFields() {}

    static String key(String owner, String name) {
        return owner.substring(owner.lastIndexOf('/') + 1) + "." + name;
    }

    static void clear() {
        CACHE.clear();
    }

    /** Owner (SRG class name) -> (name:desc -> added instance field), with initialisers; static fields are not included. */
    public static Map<String, Map<String, Added>> of(List<CoremodHookScan.Change> changes) {
        Map<String, Map<String, Added>> out = new LinkedHashMap<>();
        for (CoremodHookScan.Change c : changes) {
            ClassNode before = c.before();
            ClassNode after = c.after();
            Set<String> old = new HashSet<>();
            for (FieldNode f : before.fields) old.add(f.name + ":" + f.desc);
            for (FieldNode f : after.fields) {
                if ((f.access & Opcodes.ACC_STATIC) != 0 || old.contains(f.name + ":" + f.desc)) continue;
                out.computeIfAbsent(before.name, k -> new LinkedHashMap<>()).putIfAbsent(f.name + ":" + f.desc, new Added(before.name, f.name, f.desc, ""));
            }
        }
        for (CoremodHookScan.Change c : changes) {
            Map<String, Added> fields = out.get(c.before().name);
            if (fields == null) continue;
            try {
                initializers(c.before(), c.after(), fields);
            } catch (RuntimeException e) {
                // an unreadable constructor: the fields read as their type's default until written
            }
        }
        return out;
    }

    /** {@code owner.name:desc} -> initialiser, for the fields that have one (the hook scan's structure list). */
    public static Map<String, String> initializers(List<CoremodHookScan.Change> changes) {
        Map<String, String> out = new HashMap<>();
        for (var byOwner : of(changes).values()) {
            for (Added a : byOwner.values()) if (!a.init().isEmpty()) out.put(a.owner() + "." + a.name() + ":" + a.desc(), a.init());
        }
        return out;
    }

    /** The state keys of every added field ({@code SimpleClass.field}). */
    public static Set<String> keys(List<CoremodHookScan.Change> changes) {
        Set<String> out = new HashSet<>();
        for (var byOwner : of(changes).values()) for (Added a : byOwner.values()) out.add(a.key());
        return out;
    }

    /**
     * The stores into added fields in the constructors the transformer patched, right after a value it built without the constructor's arguments: {@code new X; dup;
     * invokespecial X.<init>()V; putfield} or a constant then {@code putfield}. Other values (computed, from arguments) are not initialisers.
     */
    private static void initializers(ClassNode before, ClassNode after, Map<String, Added> fields) {
        Map<String, MethodNode> old = new HashMap<>();
        for (MethodNode m : before.methods) old.put(m.name + m.desc, m);
        String prefix = "putfield " + before.name + ".";
        for (MethodNode m : after.methods) {
            if (!m.name.equals("<init>")) continue;
            MethodNode was = old.get(m.name + m.desc);
            if (was == null) continue;
            for (CoremodHookDiscovery.Run run : CoremodHookDiscovery.runs(CoremodHookDiscovery.text(was), CoremodHookDiscovery.text(m))) {
                List<String> a = run.added();
                for (int k = 0; k < a.size(); k++) {
                    String insn = a.get(k);
                    if (!insn.startsWith(prefix)) continue;
                    String rest = insn.substring(prefix.length());
                    int space = rest.indexOf(' ');
                    if (space <= 0) continue;
                    String id = rest.substring(0, space) + ":" + rest.substring(space + 1);
                    Added field = fields.get(id);
                    if (field == null || !field.init().isEmpty()) continue;
                    String init = initializer(a, k, field.desc());
                    if (!init.isEmpty()) fields.put(id, new Added(field.owner(), field.name(), field.desc(), init));
                }
            }
        }
    }

    private static String initializer(List<String> a, int store, String desc) {
        if (store >= 3 && desc.startsWith("L") && a.get(store - 2).equals("dup") && a.get(store - 3).startsWith("new ")) {
            String type = a.get(store - 3).substring(4);
            if (a.get(store - 1).equals("invokespecial " + type + ".<init>()V")) return "new:" + type;
            return "";
        }
        if (store < 1) return "";
        String value = constant(a.get(store - 1), desc);
        return value == null ? "" : "=" + value;
    }

    /** The value of a constant instruction (as {@link CoremodHookDiscovery#text} writes it) for a field of type {@code desc}, or null. */
    static String constant(String insn, String desc) {
        String token;
        if (insn.startsWith("ldc ")) {
            token = insn.substring(4);
        } else if (insn.startsWith("bipush ") || insn.startsWith("sipush ")) {
            token = insn.substring(7);
        } else if (insn.matches("[ilfd]const_(m1|\\d)")) {
            token = insn.substring(insn.indexOf('_') + 1);
            if (token.equals("m1")) token = "-1";
        } else {
            return null;
        }
        try {
            switch (desc) {
                case "Z", "B", "C", "S", "I" -> {
                    if (insn.charAt(0) != 'i' && insn.charAt(0) != 'b' && insn.charAt(0) != 's' && !insn.startsWith("ldc ")) return null;
                    return Integer.toString(Integer.parseInt(token));
                }
                case "J" -> {
                    return Long.toString(Long.parseLong(token));
                }
                case "F" -> {
                    return Float.toString(Float.parseFloat(token));
                }
                case "D" -> {
                    return Double.toString(Double.parseDouble(token));
                }
                case "Ljava/lang/String;" -> {
                    if (!insn.startsWith("ldc \"") || !token.endsWith("\"") || token.length() < 2) return null;
                    String s = token.substring(1, token.length() - 1);
                    return s.indexOf('\t') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0 ? null : s;
                }
                default -> {
                    return null;
                }
            }
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The added fields of the version's scan (null when this start did not scan: a cache hit, which translates nothing). */
    private static Map<String, Map<String, Added>> forVersion(String mc) {
        List<CoremodHookScan.Change> changes = CoremodAdditionMixins.changes(mc);
        if (changes == null) return null;
        Cached cached = CACHE.get(mc);
        if (cached == null || cached.from() != changes) {
            cached = new Cached(changes, of(changes));
            CACHE.put(mc, cached);
        }
        return cached.fields();
    }

    /**
     * The instructions that stand for one access of an added field: {@code getfield} becomes a read of the object's state, {@code putfield} a write; the operand
     * stack is the same before and after (no branch is added, so the class's stack map frames stay valid). Two more stack slots are needed at most.
     */
    static InsnList access(FieldInsnNode f, String keyOwner) {
        return access(f, keyOwner, Type.getType(f.desc).getInternalName());
    }

    /** {@code typeName}: the field's type by the name the run time knows it by (the access itself may name it by its obfuscated one). */
    private static InsnList access(FieldInsnNode f, String keyOwner, String typeName) {
        boolean get = f.getOpcode() == Opcodes.GETFIELD;
        Type type = Type.getType(f.desc);
        String kind;
        String value;
        switch (type.getSort()) {
            case Type.BOOLEAN, Type.BYTE, Type.CHAR, Type.SHORT, Type.INT -> { kind = "Int"; value = "I"; }
            case Type.LONG -> { kind = "Long"; value = "J"; }
            case Type.FLOAT -> { kind = "Float"; value = "F"; }
            case Type.DOUBLE -> { kind = "Double"; value = "D"; }
            default -> { kind = ""; value = "Ljava/lang/Object;"; }
        }
        InsnList call = new InsnList();
        call.add(new LdcInsnNode(key(keyOwner, f.name)));
        if (get && kind.isEmpty() && type.getSort() == Type.OBJECT) {
            // with the field's legacy type: a back reference nothing wrote reads as the owner of the object (CoremodState.get)
            call.add(new LdcInsnNode(typeName));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FIELDS, "get", "(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/Object;", false));
            call.add(new TypeInsnNode(Opcodes.CHECKCAST, type.getInternalName()));
        } else if (get) {
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FIELDS, "get" + kind, "(Ljava/lang/Object;Ljava/lang/String;)" + value, false));
            if (kind.isEmpty()) call.add(new TypeInsnNode(Opcodes.CHECKCAST, type.getInternalName()));
        } else {
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FIELDS, "put" + kind, "(Ljava/lang/Object;" + value + "Ljava/lang/String;)V", false));
        }
        return call;
    }

    /**
     * Rewrites every instance access of a field a coremod added to a Minecraft class, in every class of {@code classes} (legacy names, after the coremods ran),
     * to the run time's per-object state. A field the shim class itself declares (or models as a virtual field) is left to the shim. {@code peers}: the
     * classes of the other jars of the set ({@link LegacyJarTransformer#scan}). Returns how many accesses.
     */
    static int rewrite(LegacyJar jar, Map<String, byte[]> classes, ShimIndex shim, Map<String, ClassInfo> peers) {
        return rewrite(jar.version, forVersion(jar.version.id()), classes, shim, peers);
    }

    static int rewrite(LegacyVersion version, Map<String, Map<String, Added>> fields, Map<String, byte[]> classes, ShimIndex shim, Map<String, ClassInfo> peers) {
        if (fields == null || fields.isEmpty()) return 0;
        // the shim's own fields win: a coremod field the layer already models (a Forge-added field of the same name) stays the shim's
        Map<String, Map<String, Added>> applied = new HashMap<>();
        Set<String> names = new HashSet<>();
        for (var e : fields.entrySet()) {
            for (Added a : e.getValue().values()) {
                if (shimDeclares(shim, version.shimPrefix() + e.getKey(), a.name()) || shimDeclares(shim, version.linkPrefix() + e.getKey(), a.name())) continue;
                applied.computeIfAbsent(e.getKey(), k -> new HashMap<>()).put(a.name() + ":" + a.desc(), a);
                names.add(a.name());
            }
        }
        if (applied.isEmpty()) return 0;
        List<byte[]> needles = new ArrayList<>();
        for (String n : names) needles.add(n.getBytes(StandardCharsets.UTF_8));
        Supers supers = new Supers(version, classes, peers);
        int total = 0;
        for (var e : classes.entrySet()) {
            String name = e.getKey();
            if (name.startsWith("META-INF/") || name.startsWith(CoremodAdditionMixins.PACKAGE)) continue;
            byte[] bytes = e.getValue();
            boolean mentions = false;
            for (byte[] needle : needles) {
                if (indexOf(bytes, needle) >= 0) {
                    mentions = true;
                    break;
                }
            }
            if (!mentions) continue;
            try {
                ClassNode node = new ClassNode();
                new ClassReader(bytes).accept(node, 0);
                int n = 0;
                for (MethodNode m : node.methods) {
                    boolean touched = false;
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (!(insn instanceof FieldInsnNode f) || (f.getOpcode() != Opcodes.GETFIELD && f.getOpcode() != Opcodes.PUTFIELD)) continue;
                        String owner = declaring(f.owner, f.name, supers.named(f.desc), applied, supers);
                        if (owner == null) continue;
                        m.instructions.insert(f, access(f, owner, supers.game(Type.getType(f.desc).getInternalName())));
                        m.instructions.remove(f);
                        touched = true;
                        n++;
                    }
                    if (touched) m.maxStack += 2;
                }
                if (n == 0) continue;
                ClassWriter writer = new ClassWriter(0);
                node.accept(writer);
                e.setValue(writer.toByteArray());
                total += n;
            } catch (RuntimeException ex) {
                // an unreadable class stays as it was (its accesses then link like any field the shim lacks)
            }
        }
        return total;
    }

    /** The added fields of this start whose name one of the classes mentions, with their owners: what {@link #rewrite} can come to act on in them. */
    static List<String> mentioned(LegacyVersion version, java.util.Collection<byte[]> classes) {
        Map<String, Map<String, Added>> fields = forVersion(version.id());
        if (fields == null || fields.isEmpty()) return List.of();
        Map<String, List<String>> byName = new java.util.TreeMap<>();
        for (var e : fields.entrySet()) for (Added a : e.getValue().values()) byName.computeIfAbsent(a.name(), k -> new ArrayList<>()).add(e.getKey() + "." + a.name() + ":" + a.desc());
        List<String> out = new ArrayList<>();
        byName.forEach((name, of) -> {
            byte[] needle = name.getBytes(StandardCharsets.UTF_8);
            for (byte[] c : classes) {
                if (indexOf(c, needle) < 0) continue;
                of.sort(null);
                out.addAll(of);
                break;
            }
        });
        return out;
    }

    /** Whether the shim class (or a shim superclass) declares the field or models it as a virtual field ({@code mcc$get$<name>}). */
    private static boolean shimDeclares(ShimIndex shim, String shimClass, String field) {
        if (shim == null) return false;
        String getter = ShimIndex.GETTER_PREFIX + field + "(";
        ClassInfo info = shim.get(shimClass);
        for (int depth = 0; info != null && depth < 32; depth++) {
            if (info.hasFieldNamed(field)) return true;
            for (String m : info.methods.keySet()) if (m.startsWith(getter)) return true;
            info = info.superName == null ? null : shim.get(info.superName);
        }
        return false;
    }

    /**
     * The Minecraft class that got the field {@code name:desc} when an access names {@code owner}: the class itself, or the first class up its superclass
     * chain that got it, when no class on the way declares a field of that name and type. A transformer that patches every subclass of a game class names
     * the subclass, and its chain often leaves the jar: through a library mod's base class, or through a game class between it and the patched one
     * (a block class over {@code BlockContainer}, the field on {@code Block}). Null when it is no added field.
     * <p>In the jars of the id-based versions the game's classes still have their obfuscated names here, the added fields are listed by the readable ones. Such a
     * jar may also carry its own copy of the patched class with the field in it (Crafting Dead's {@code bbj}): the copy is dropped, so the added field counts.
     */
    private static String declaring(String owner, String name, String desc, Map<String, Map<String, Added>> applied, Supers supers) {
        String id = name + ":" + desc;
        String c = owner;
        for (int depth = 0; c != null && depth < 64; depth++) {
            Map<String, Added> added = applied.get(supers.game(c));
            if (added != null && added.containsKey(id)) return supers.game(c); // the name its value is kept under
            if (supers.declares(c, name, desc)) return null; // the mod's class declares the field itself
            c = supers.of(c);
        }
        return null;
    }

    /** The superclasses of the set's classes and of Minecraft's, all by their legacy names: the jar's own classes, then the other jars', then Minecraft's. */
    private static final class Supers {
        private final LegacyVersion version;
        private final Map<String, byte[]> classes;
        private final Map<String, ClassInfo> peers;
        private final Map<String, ClassInfo> own = new HashMap<>();
        /** The obfuscated names of the game's classes in a jar of an id-based version, else null. */
        private final NotchNames notch;
        /** The other jars' classes by the names they have in their jars; built when a chain first leaves this jar. */

        Supers(LegacyVersion version, Map<String, byte[]> classes, Map<String, ClassInfo> peers) {
            this.version = version;
            this.classes = classes;
            this.peers = peers;
            this.notch = version.numericIds() ? NotchNames.get(version.id()) : null;
        }

        /** The readable name of a class of the game that is named by its obfuscated one; any other name as it is. */
        String game(String c) {
            String mcp = notch == null || c.indexOf('/') >= 0 ? null : notch.mcpClass(c);
            return mcp == null ? c : mcp;
        }

        /** A field descriptor with the readable name of its class. */
        String named(String desc) {
            int l = desc.indexOf('L');
            return notch == null || l < 0 ? desc : desc.substring(0, l + 1) + game(desc.substring(l + 1, desc.length() - 1)) + ";";
        }

        String of(String c) {
            ClassInfo info = own(c);
            if (info != null) return info.superName;
            ClassInfo peer = peer(c);
            if (peer != null) return peer.originalSupers == null ? null : peer.originalSupers[0];
            LegacyHierarchyData.Entry game = LegacyHierarchyData.forVersion(version).get(game(c));
            return game == null ? null : game.superName();
        }

        boolean declares(String c, String name, String desc) {
            ClassInfo info = own(c);
            if (info != null) return info.hasField(name, desc);
            // a peer's descriptors are translated; the name decides
            ClassInfo peer = peer(c);
            return peer != null && peer.hasFieldNamed(name);
        }

        private ClassInfo own(String c) {
            byte[] bytes = classes.get(c);
            return bytes == null ? null : own.computeIfAbsent(c, k -> ShimIndexGenerator.read(new ClassReader(bytes)));
        }

        private ClassInfo peer(String c) {
            return SetView.of(peers).byOriginal(c);
        }
    }

    private static int indexOf(byte[] data, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= data.length; i++) {
            for (int j = 0; j < needle.length; j++) if (data[i + j] != needle[j]) continue outer;
            return i;
        }
        return -1;
    }
}
