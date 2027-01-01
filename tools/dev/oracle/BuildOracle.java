import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;

/**
 * Builds the vanilla 1.7.10 oracle: the real game's block, item and tile entity classes as a 1.7.10 test mod (an empty @Mod, id lcoracle) that the loader translates
 * like any mod, so the server self test (OracleSelfTest) can ask them and the shim's vanilla objects the same questions and log where they
 * differ.
 *
 * <ul>
 * <li>The client jar is remapped from notch to SRG names (a 1.7.10 mod's own format), members looked up along the class hierarchy.</li>
 * <li>Every class {@code net/minecraft/block/Block*}, {@code net/minecraft/item/Item*} and {@code net/minecraft/tileentity/TileEntity*}
 * below its base (not Block, Item, ItemStack, TileEntity; no nested classes) is copied to {@code lcoracle/...}. Only what makes the copy
 * the real class moves with it: its own name, its superclass when that is copied too, the construction of copied classes and member
 * accesses on {@code this} (found by data flow). Everything else (instanceof, casts, other objects, other classes' statics) still names
 * the game API, so the oracle sees the shim's world, blocks and items as 1.7.10 code would.</li>
 * <li>{@code lcoracle/Registry.run()} runs 1.7.10's own Block.registerBlocks and Item.registerItems into registries of its own
 * ({@code Registry.blocks}, {@code Registry.items}): the oracle objects with vanilla's constructor arguments and setters.</li>
 * </ul>
 *
 * usage (tools/dev/oracle/build_oracle.sh): java -cp asm:asm-tree:asm-analysis:asm-commons BuildOracle.java client-1.7.10.jar joined.srg out.jar
 */
public class BuildOracle {
    static final Map<String, String> classes = new HashMap<>();          // notch -> srg
    static final Map<String, String> fields = new HashMap<>();           // notchOwner/name -> srg name
    static final Map<String, String> methods = new HashMap<>();          // notchOwner/name desc -> srg name
    static final Map<String, ClassNode> notchNodes = new HashMap<>();
    static final Map<String, ClassNode> srgNodes = new HashMap<>();
    static final Set<String> selected = new TreeSet<>();
    /** 1.7.10's super classes, before relocate renames the copies' supers. */
    static final Map<String, String> origSuper = new HashMap<>();
    /** Inner classes of the copies (ItemArmor's dispenser behaviour), copied with them. */
    static final Set<String> inners = new TreeSet<>();
    static final String PREFIX = "lcoracle/";
    /** The runtime's collector for the oracle's registries (the shim's registries are read-only views of the modern game's). */
    static final String HELPER = "org/kylebeep/legacyconnector/v1_7_10/entity/OracleRegistry";
    static final Set<String> REGISTRY_TYPES = Set.of("net/minecraft/util/RegistryNamespaced", "net/minecraft/util/RegistrySimple",
            "net/minecraft/util/RegistryNamespacedDefaultedByKey", "net/minecraft/util/IRegistry");
    static final Map<String, String> REGISTRY_CALLS = Map.of("func_148756_a", "add", "func_148742_b", "keys", "func_82594_a", "get",
            "iterator", "iterator", "func_82595_a", "put", "func_148754_a", "byId", "func_148750_c", "contains", "func_148757_b", "idOf");

    public static void main(String[] args) throws Exception {
        for (String line : Files.readAllLines(Path.of(args[1]))) {
            String[] p = line.split(" ");
            switch (p[0]) {
                case "CL:" -> classes.put(p[1], p[2]);
                case "FD:" -> fields.put(p[1], p[2].substring(p[2].lastIndexOf('/') + 1));
                case "MD:" -> methods.put(p[1] + " " + p[2], p[3].substring(p[3].lastIndexOf('/') + 1));
                default -> { }
            }
        }
        try (ZipFile zip = new ZipFile(args[0])) {
            for (var e = zip.entries(); e.hasMoreElements(); ) {
                ZipEntry entry = e.nextElement();
                if (!entry.getName().endsWith(".class")) continue;
                ClassNode node = new ClassNode();
                try (InputStream in = zip.getInputStream(entry)) {
                    new ClassReader(in).accept(node, 0);
                }
                notchNodes.put(node.name, node);
            }
        }
        Remapper srg = new Remapper() {
            @Override
            public String map(String name) {
                return classes.getOrDefault(name, name);
            }

            @Override
            public String mapFieldName(String owner, String name, String desc) {
                String found = lookup(owner, c -> fields.get(c + "/" + name));
                return found != null ? found : name;
            }

            @Override
            public String mapMethodName(String owner, String name, String desc) {
                if (name.startsWith("<")) return name;
                String found = lookup(owner, c -> methods.get(c + "/" + name + " " + desc));
                return found != null ? found : name;
            }
        };
        for (ClassNode notch : notchNodes.values()) {
            String name = classes.get(notch.name);
            if (name == null || !name.startsWith("net/minecraft/")) continue;
            ClassNode out = new ClassNode();
            notch.accept(new ClassRemapper(out, srg));
            srgNodes.put(out.name, out);
        }
        for (String name : srgNodes.keySet()) {
            if (name.contains("$")) continue;
            String simple = name.substring(name.lastIndexOf('/') + 1);
            if (name.startsWith("net/minecraft/block/Block") && !simple.equals("Block") && !simple.equals("BlockEventData")) selected.add(name);
            if (name.startsWith("net/minecraft/item/Item") && !simple.equals("Item") && !simple.equals("ItemStack")) selected.add(name);
            if (name.startsWith("net/minecraft/tileentity/TileEntity") && !simple.equals("TileEntity")) selected.add(name);
        }
        // keep only classes whose chain down to the base is all copied (a Block* class extending something else is left out)
        boolean changed = true;
        while (changed) changed = selected.removeIf(n -> !chainCopied(srgNodes.get(n)));
        srgNodes.forEach((k, v) -> origSuper.put(k, v.superName));
        Map<String, byte[]> out = new TreeMap<>();
        for (String name : srgNodes.keySet()) {
            int d = name.indexOf('$');
            // (not enums: ItemArmor.ArmorMaterial is API the registration hands in)
            if (d > 0 && selected.contains(name.substring(0, d)) && (srgNodes.get(name).access & Opcodes.ACC_ENUM) == 0) inners.add(name);
        }
        for (String name : selected) {
            ClassNode node = srgNodes.get(name);
            relocate(node);
            linkInners(node, name);
            out.put(oracle(name) + ".class", write(node));
        }
        for (String name : inners) out.put(oracle(name) + ".class", write(copyInner(name)));
        out.put(PREFIX + "Registry.class", registry());
        out.put(PREFIX + "OracleMod.class", modClass());
        System.out.println("oracle: " + (out.size() - 2) + " classes -> " + args[2]);
        repair(out);
        int bad = verify(out);
        try (JarOutputStream jar = new JarOutputStream(new FileOutputStream(args[2]))) {
            for (var e : out.entrySet()) {
                jar.putNextEntry(new JarEntry(e.getKey()));
                jar.write(e.getValue());
                jar.closeEntry();
            }
        }
        if (bad > 0) System.out.println("oracle: " + bad + " method(s) fail verification (above); the game will reject their classes");
    }

    /**
     * Verifies every generated method the way the JVM will, with 1.7.10's hierarchy and the oracle classes under their copies (the loader
     * only renames net/minecraft to the shim, so assignability is the same after translation). Prints each failure; returns the count.
     */
    static int verify(Map<String, byte[]> out) {
        int bad = 0;
        for (var e : out.entrySet()) {
            ClassNode cn = new ClassNode();
            new ClassReader(e.getValue()).accept(cn, ClassReader.SKIP_FRAMES);
            for (MethodNode m : cn.methods) {
                String err = verifyError(cn, m);
                if (err != null && ++bad <= 60) System.out.println("  verify: " + cn.name + "." + m.name + m.desc + ": " + err);
            }
        }
        return bad;
    }

    /**
     * Makes every generated method verifiable. A copy's setter that returns {@code this} under its 1.7.10 return type (ItemFood.setPotionEffect
     * returns ItemFood) returns the oracle class instead, at its declaration and every call. A method that still fails hands the oracle object to
     * game code typed with the 1.7.10 class (rail shape updates pass {@code this} to the game's BlockRailBase.Rail): the oracle never asks those,
     * so their body throws. Prints what it changed.
     */
    static void repair(Map<String, byte[]> out) {
        Map<String, ClassNode> nodes = new LinkedHashMap<>();
        for (var e : out.entrySet()) {
            ClassNode cn = new ClassNode();
            new ClassReader(e.getValue()).accept(cn, ClassReader.SKIP_FRAMES);
            nodes.put(e.getKey(), cn);
        }
        // Item.getItemFromBlock / Block.getBlockFromItem look names up in the game's registries, which hold no oracle object: the oracle's own
        // registries answer for its objects (a block that drops itself drops its oracle item)
        for (ClassNode cn : nodes.values()) {
            for (MethodNode m : cn.methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (!(insn instanceof MethodInsnNode mi) || mi.getOpcode() != Opcodes.INVOKESTATIC) continue;
                    if (mi.owner.equals("net/minecraft/item/Item") && mi.name.equals("func_150898_a") && mi.desc.equals("(Lnet/minecraft/block/Block;)Lnet/minecraft/item/Item;")) {
                        mi.owner = HELPER;
                        mi.name = "itemOf";
                        mi.desc = "(Ljava/lang/Object;)Lnet/minecraft/item/Item;";
                    } else if (mi.owner.equals("net/minecraft/block/Block") && mi.name.equals("func_149634_a") && mi.desc.equals("(Lnet/minecraft/item/Item;)Lnet/minecraft/block/Block;")) {
                        mi.owner = HELPER;
                        mi.name = "blockOf";
                        mi.desc = "(Ljava/lang/Object;)Lnet/minecraft/block/Block;";
                    }
                }
            }
        }
        List<String[]> renames = new ArrayList<>(); // declaring class, name, old desc, new desc
        for (ClassNode cn : nodes.values()) {
            for (MethodNode m : cn.methods) {
                if (verifyError(cn, m) == null) continue;
                Type r = Type.getReturnType(m.desc);
                if (r.getSort() != Type.OBJECT || !selected.contains(r.getInternalName()) || !subclassOf(cn.name, oracle(r.getInternalName()))) continue;
                String old = m.desc;
                m.desc = Type.getMethodDescriptor(Type.getObjectType(oracle(r.getInternalName())), Type.getArgumentTypes(old));
                if (verifyError(cn, m) == null) renames.add(new String[] {cn.name, m.name, old, m.desc});
                else m.desc = old;
            }
        }
        for (ClassNode cn : nodes.values()) {
            for (MethodNode m : cn.methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (!(insn instanceof MethodInsnNode mi)) continue;
                    for (String[] rn : renames) {
                        if (mi.name.equals(rn[1]) && mi.desc.equals(rn[2]) && subclassOf(mi.owner, rn[0])) mi.desc = rn[3];
                    }
                }
            }
        }
        for (String[] rn : renames) System.out.println("  oracle return type: " + rn[0] + "." + rn[1] + rn[2]);
        for (var e : nodes.entrySet()) {
            ClassNode cn = e.getValue();
            boolean changed = false;
            for (MethodNode m : cn.methods) {
                if (verifyError(cn, m) == null) continue;
                System.out.println("  throws (hands the oracle object to game code): " + cn.name + "." + m.name + m.desc);
                m.instructions.clear();
                m.tryCatchBlocks.clear();
                m.localVariables = null;
                m.instructions.add(new TypeInsnNode(Opcodes.NEW, "java/lang/UnsupportedOperationException"));
                m.instructions.add(new InsnNode(Opcodes.DUP));
                m.instructions.add(new LdcInsnNode("vanilla oracle: " + cn.name + "." + m.name + " is not verifiable as a copy"));
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/UnsupportedOperationException", "<init>", "(Ljava/lang/String;)V", false));
                m.instructions.add(new InsnNode(Opcodes.ATHROW));
                changed = true;
            }
            if (changed || !renames.isEmpty()) e.setValue(cn);
        }
        for (var e : nodes.entrySet()) out.put(e.getKey(), write(e.getValue()));
    }

    static boolean subclassOf(String c, String ancestor) {
        for (String x = c; x != null; x = superOf(x)) if (x.equals(ancestor)) return true;
        return false;
    }

    /** The JVM's verdict on a method, with 1.7.10's hierarchy and the oracle classes under their copies; null when it verifies. */
    static String verifyError(ClassNode cn, MethodNode m) {
        if ((m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) return null;
        Analyzer<BasicValue> a = new Analyzer<>(new SimpleVerifier(Opcodes.ASM9, Type.getObjectType(cn.name), Type.getObjectType(cn.superName), null, false) {
            @Override
            protected boolean isInterface(Type t) {
                return BuildOracle.isInterface(t.getInternalName());
            }

            @Override
            protected Type getSuperClass(Type t) {
                String s = superOf(t.getInternalName());
                return s == null ? null : Type.getObjectType(s);
            }

            @Override
            protected boolean isAssignableFrom(Type expected, Type actual) {
                if (expected.equals(actual)) return true;
                if (expected.getSort() == Type.ARRAY && actual.getSort() == Type.ARRAY) {
                    if (expected.getDimensions() != actual.getDimensions()) return expected.getElementType().getInternalName().equals("java/lang/Object");
                    Type ee = expected.getElementType(), ae = actual.getElementType();
                    return ee.getSort() == Type.OBJECT && ae.getSort() == Type.OBJECT ? isAssignableFrom(ee, ae) : ee.equals(ae);
                }
                if (expected.getSort() != Type.OBJECT) return false;
                if (expected.getInternalName().equals("java/lang/Object") || isInterface(expected)) return true;
                if (actual.getSort() != Type.OBJECT) return false;
                return subclassOf(actual.getInternalName(), expected.getInternalName());
            }

            @Override
            protected Class<?> getClass(Type t) {
                throw new UnsupportedOperationException(t.toString());
            }
        });
        try {
            a.analyze(cn.name, m);
            return null;
        } catch (AnalyzerException | RuntimeException ex) {
            return ex.getMessage();
        }
    }

    static boolean chainCopied(ClassNode node) {
        for (String c = node.superName; c != null; c = srgNodes.containsKey(c) ? srgNodes.get(c).superName : null) {
            if (c.equals("net/minecraft/block/Block") || c.equals("net/minecraft/item/Item") || c.equals("net/minecraft/tileentity/TileEntity")) return true;
            if (!selected.contains(c)) return false;
        }
        return false;
    }

    /** The names an inner class and its outer class's references to it move: the outer class and all its inner classes. */
    static Map<String, String> innerMap(String outer) {
        Map<String, String> map = new HashMap<>();
        map.put(outer, oracle(outer));
        for (String in : inners) if (in.startsWith(outer + "$")) map.put(in, oracle(in));
        return map;
    }

    /** An inner class of a copy, under the oracle name, with its outer class (this$0, accessors, constructor arguments) the copy. */
    static ClassNode copyInner(String name) {
        ClassNode copy = new ClassNode();
        srgNodes.get(name).accept(new ClassRemapper(copy, new SimpleRemapper(innerMap(name.substring(0, name.indexOf('$'))))));
        copy.access = (copy.access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC;
        for (MethodNode m : copy.methods) {
            if (m.name.equals("<init>")) m.access = (m.access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC;
        }
        copy.innerClasses.clear();
        copy.outerClass = null;
        copy.outerMethod = null;
        copy.outerMethodDesc = null;
        copy.nestHostClass = null;
        copy.nestMembers = null;
        copy.sourceFile = null;
        return copy;
    }

    /** A copy's references to its inner classes (and its synthetic accessors they call) use the inner copies. */
    static void linkInners(ClassNode node, String outer) {
        Map<String, String> map = innerMap(outer);
        if (map.size() == 1) return;
        Remapper r = new SimpleRemapper(map);
        for (MethodNode m : node.methods) {
            boolean accessor = (m.access & Opcodes.ACC_SYNTHETIC) != 0 && (m.access & Opcodes.ACC_STATIC) != 0 && m.name.startsWith("access$");
            if (accessor) m.desc = r.mapMethodDesc(m.desc);
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof TypeInsnNode t && map.containsKey(t.desc) && !t.desc.equals(outer)) t.desc = map.get(t.desc);
                else if (insn instanceof MethodInsnNode mi && (inners.contains(mi.owner) && map.containsKey(mi.owner) || mi.name.startsWith("access$") && mi.owner.equals(oracle(outer)))) {
                    mi.owner = r.map(mi.owner) == null ? mi.owner : r.map(mi.owner);
                    mi.desc = r.mapMethodDesc(mi.desc);
                } else if (insn instanceof FieldInsnNode f && inners.contains(f.owner) && map.containsKey(f.owner)) {
                    f.owner = map.get(f.owner);
                    f.desc = r.mapDesc(f.desc);
                }
            }
        }
    }

    static String oracle(String name) {
        return PREFIX + name.substring("net/minecraft/".length());
    }

    /** Looks a member up on the notch class and its supertypes. */
    static String lookup(String owner, java.util.function.Function<String, String> find) {
        Deque<String> todo = new ArrayDeque<>(List.of(owner));
        Set<String> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            String c = todo.poll();
            if (!seen.add(c)) continue;
            String r = find.apply(c);
            if (r != null) return r;
            ClassNode n = notchNodes.get(c);
            if (n == null) continue;
            if (n.superName != null) todo.add(n.superName);
            todo.addAll(n.interfaces);
        }
        return null;
    }

    /** Whether {@code owner} is the class itself or one of its copied superclasses (members reached through {@code this}). */
    static boolean ownChain(ClassNode node, String owner) {
        for (String c = node.name; c != null && selected.contains(c); c = srgNodes.containsKey(c) ? srgNodes.get(c).superName : null) {
            if (c.equals(owner)) return true;
        }
        return false;
    }

    static void relocate(ClassNode node) throws AnalyzerException {
        String self = node.name;
        for (MethodNode m : node.methods) {
            boolean[] thisRecv = receivers(self, m);
            int i = 0;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                int idx = i++;
                if (insn instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && selected.contains(t.desc)) {
                    t.desc = oracle(t.desc);
                } else if (insn instanceof MethodInsnNode mi) {
                    if (mi.getOpcode() == Opcodes.INVOKESPECIAL && selected.contains(mi.owner)) {
                        if (mi.name.equals("<init>") || thisRecv[idx]) {
                            mi.owner = oracle(mi.owner);
                        } else {
                            // a private method of another object (BlockLiquid's static flow helper on Blocks.flowing_water: a game block,
                            // not an oracle one): asked of that object's class instead
                            mi.setOpcode(Opcodes.INVOKEVIRTUAL);
                        }
                    }
                    else if (mi.getOpcode() == Opcodes.INVOKESTATIC && ownChain(node, mi.owner)) mi.owner = oracle(mi.owner);
                    else if (mi.getOpcode() == Opcodes.INVOKEVIRTUAL && ownChain(node, mi.owner) && thisRecv[idx]) mi.owner = oracle(mi.owner);
                } else if (insn instanceof FieldInsnNode f) {
                    boolean isStatic = f.getOpcode() == Opcodes.GETSTATIC || f.getOpcode() == Opcodes.PUTSTATIC;
                    if (ownChain(node, f.owner) && (isStatic || thisRecv[idx])) f.owner = oracle(f.owner);
                }
            }
        }
        node.name = oracle(self);
        // 1.7.10's registration called these constructors from their own package; lcoracle/Registry is in another
        for (MethodNode m : node.methods) {
            if (m.name.equals("<init>")) m.access = (m.access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC;
        }
        node.access = (node.access & ~Opcodes.ACC_PRIVATE) | Opcodes.ACC_PUBLIC;
        if (selected.contains(node.superName)) node.superName = oracle(node.superName);
        node.innerClasses.clear();
        node.outerClass = null;
        node.outerMethod = null;
        node.outerMethodDesc = null;
        node.nestHostClass = null;
        node.nestMembers = null;
        node.sourceFile = null;
    }

    /** Per instruction: whether the member access's receiver is always {@code this}. */
    static boolean[] receivers(String owner, MethodNode m) throws AnalyzerException {
        boolean[] out = new boolean[m.instructions.size()];
        if ((m.access & Opcodes.ACC_STATIC) != 0 || m.instructions.size() == 0) return out;
        Analyzer<ThisValue> analyzer = new Analyzer<>(new ThisInterpreter());
        Frame<ThisValue>[] frames = analyzer.analyze(owner, m);
        for (int i = 0; i < out.length; i++) {
            AbstractInsnNode insn = m.instructions.get(i);
            Frame<ThisValue> f = frames[i];
            if (f == null) continue;
            int depth = -1;
            if (insn instanceof MethodInsnNode mi && (mi.getOpcode() == Opcodes.INVOKEVIRTUAL || mi.getOpcode() == Opcodes.INVOKESPECIAL && !mi.name.equals("<init>"))) depth = Type.getArgumentTypes(mi.desc).length;
            else if (insn instanceof FieldInsnNode fi && fi.getOpcode() == Opcodes.GETFIELD) depth = 0;
            else if (insn instanceof FieldInsnNode fi && fi.getOpcode() == Opcodes.PUTFIELD) depth = 1;
            if (depth < 0) continue;
            ThisValue v = f.getStack(f.getStackSize() - 1 - depth);
            out[i] = v != null && v.isThis;
        }
        return out;
    }

    static final class ThisValue implements Value {
        final int size;
        final boolean isThis;

        ThisValue(int size, boolean isThis) {
            this.size = size;
            this.isThis = isThis;
        }

        @Override
        public int getSize() {
            return size;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof ThisValue t && t.size == size && t.isThis == isThis;
        }

        @Override
        public int hashCode() {
            return size * 2 + (isThis ? 1 : 0);
        }
    }

    /** Tracks one bit through the frames: the value is the method's {@code this}. */
    static final class ThisInterpreter extends Interpreter<ThisValue> {
        ThisInterpreter() {
            super(Opcodes.ASM9);
        }

        static ThisValue of(Type t) {
            return t == null ? new ThisValue(1, false) : t == Type.VOID_TYPE ? null : new ThisValue(t.getSize(), false);
        }

        @Override
        public ThisValue newValue(Type type) {
            return of(type);
        }

        @Override
        public ThisValue newParameterValue(boolean isInstanceMethod, int local, Type type) {
            return isInstanceMethod && local == 0 ? new ThisValue(1, true) : of(type);
        }

        @Override
        public ThisValue newOperation(AbstractInsnNode insn) {
            return switch (insn.getOpcode()) {
                case Opcodes.LCONST_0, Opcodes.LCONST_1, Opcodes.DCONST_0, Opcodes.DCONST_1 -> new ThisValue(2, false);
                case Opcodes.LDC -> new ThisValue(((LdcInsnNode) insn).cst instanceof Long || ((LdcInsnNode) insn).cst instanceof Double ? 2 : 1, false);
                case Opcodes.GETSTATIC -> of(Type.getType(((FieldInsnNode) insn).desc));
                default -> new ThisValue(1, false);
            };
        }

        @Override
        public ThisValue copyOperation(AbstractInsnNode insn, ThisValue value) {
            return value;
        }

        @Override
        public ThisValue unaryOperation(AbstractInsnNode insn, ThisValue value) {
            return switch (insn.getOpcode()) {
                case Opcodes.LNEG, Opcodes.DNEG, Opcodes.I2L, Opcodes.I2D, Opcodes.L2D, Opcodes.F2L, Opcodes.F2D, Opcodes.D2L -> new ThisValue(2, false);
                case Opcodes.GETFIELD -> of(Type.getType(((FieldInsnNode) insn).desc));
                case Opcodes.IFEQ, Opcodes.IFNE, Opcodes.IFLT, Opcodes.IFGE, Opcodes.IFGT, Opcodes.IFLE, Opcodes.TABLESWITCH, Opcodes.LOOKUPSWITCH,
                        Opcodes.IRETURN, Opcodes.LRETURN, Opcodes.FRETURN, Opcodes.DRETURN, Opcodes.ARETURN, Opcodes.PUTSTATIC, Opcodes.ATHROW,
                        Opcodes.MONITORENTER, Opcodes.MONITOREXIT, Opcodes.IFNULL, Opcodes.IFNONNULL -> null;
                case Opcodes.CHECKCAST -> value; // a cast of this is still this
                default -> new ThisValue(1, false);
            };
        }

        @Override
        public ThisValue binaryOperation(AbstractInsnNode insn, ThisValue a, ThisValue b) {
            return switch (insn.getOpcode()) {
                case Opcodes.LALOAD, Opcodes.DALOAD, Opcodes.LADD, Opcodes.DADD, Opcodes.LSUB, Opcodes.DSUB, Opcodes.LMUL, Opcodes.DMUL, Opcodes.LDIV,
                        Opcodes.DDIV, Opcodes.LREM, Opcodes.DREM, Opcodes.LSHL, Opcodes.LSHR, Opcodes.LUSHR, Opcodes.LAND, Opcodes.LOR, Opcodes.LXOR ->
                        new ThisValue(2, false);
                case Opcodes.IF_ICMPEQ, Opcodes.IF_ICMPNE, Opcodes.IF_ICMPLT, Opcodes.IF_ICMPGE, Opcodes.IF_ICMPGT, Opcodes.IF_ICMPLE, Opcodes.IF_ACMPEQ,
                        Opcodes.IF_ACMPNE, Opcodes.PUTFIELD -> null;
                default -> new ThisValue(1, false);
            };
        }

        @Override
        public ThisValue ternaryOperation(AbstractInsnNode insn, ThisValue a, ThisValue b, ThisValue c) {
            return null;
        }

        @Override
        public ThisValue naryOperation(AbstractInsnNode insn, List<? extends ThisValue> values) {
            if (insn instanceof MethodInsnNode mi) return of(Type.getReturnType(mi.desc));
            if (insn instanceof InvokeDynamicInsnNode id) return of(Type.getReturnType(id.desc));
            return new ThisValue(1, false); // MULTIANEWARRAY
        }

        @Override
        public void returnOperation(AbstractInsnNode insn, ThisValue value, ThisValue expected) {
        }

        @Override
        public ThisValue merge(ThisValue a, ThisValue b) {
            if (a == null || b == null) return a == null ? b : a;
            if (a.size != b.size) return new ThisValue(Math.min(a.size, b.size), false);
            return a.isThis && b.isThis ? a : a.isThis ? b : a;
        }
    }

    /**
     * lcoracle/Registry: 1.7.10's Block.registerBlocks and Item.registerItems (and the private static helpers they call) copied into
     * static methods, with the two registry fields pointing at its own registries and copied classes constructed as oracle classes.
     */
    static byte[] registry() {
        ClassNode reg = new ClassNode();
        reg.version = Opcodes.V1_6;
        reg.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER;
        reg.name = PREFIX + "Registry";
        reg.superName = "java/lang/Object";
        String blocksDesc = "Ljava/lang/Object;", itemsDesc = "Ljava/lang/Object;";
        reg.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "blocks", blocksDesc, null, null));
        reg.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "items", itemsDesc, null, null));

        Map<String, String> copied = new LinkedHashMap<>(); // owner.name+desc -> new name in Registry
        Deque<String[]> todo = new ArrayDeque<>();
        todo.add(new String[] {"net/minecraft/block/Block", "func_149671_p", "()V"});
        todo.add(new String[] {"net/minecraft/item/Item", "func_150900_l", "()V"});
        List<MethodNode> outMethods = new ArrayList<>();
        while (!todo.isEmpty()) {
            String[] t = todo.poll();
            String key = t[0] + "." + t[1] + t[2];
            if (copied.containsKey(key)) continue;
            String newName = (t[0].endsWith("Block") ? "block_" : "item_") + t[1];
            copied.put(key, newName);
            MethodNode src = srgNodes.get(t[0]).methods.stream().filter(m -> m.name.equals(t[1]) && m.desc.equals(t[2])).findFirst().orElseThrow();
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, newName, src.desc, null, null);
            src.accept(m);
            m.name = newName;
            m.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                // Every object the block registration touches is an oracle block (it only creates them and reads its own registry); the
                // item registration creates oracle items around the game's blocks (Blocks.*): there only item classes move.
                boolean blockSide = key.startsWith("net/minecraft/block/Block.");
                java.util.function.Predicate<String> moves = o -> selected.contains(o) && (blockSide || o.startsWith("net/minecraft/item/"));
                if (insn instanceof TypeInsnNode ti && ti.getOpcode() == Opcodes.NEW && selected.contains(ti.desc)) {
                    ti.desc = oracle(ti.desc);
                } else if (insn instanceof TypeInsnNode ti && (ti.getOpcode() == Opcodes.CHECKCAST || ti.getOpcode() == Opcodes.INSTANCEOF) && moves.test(ti.desc)) {
                    ti.desc = oracle(ti.desc);
                } else if (insn instanceof FieldInsnNode f && f.getOpcode() != Opcodes.GETSTATIC && f.getOpcode() != Opcodes.PUTSTATIC && moves.test(f.owner)) {
                    f.owner = oracle(f.owner);
                } else if (insn instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKEVIRTUAL && moves.test(mi.owner)) {
                    mi.owner = oracle(mi.owner);
                    castResult(m, mi, moves);
                } else if (insn instanceof MethodInsnNode mi) {
                    if (REGISTRY_TYPES.contains(mi.owner) && mi.getOpcode() != Opcodes.INVOKESPECIAL && mi.getOpcode() != Opcodes.INVOKESTATIC) {
                        String to = REGISTRY_CALLS.get(mi.name);
                        if (to == null) throw new IllegalStateException("registry call without a collector method: " + mi.name + mi.desc);
                        mi.setOpcode(Opcodes.INVOKESTATIC);
                        mi.owner = HELPER;
                        mi.name = to;
                        mi.desc = "(Ljava/lang/Object;" + mi.desc.substring(1);
                        mi.itf = false;
                    } else if (mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.name.equals("<init>") && selected.contains(mi.owner)) {
                        mi.owner = oracle(mi.owner);
                    } else if (mi.getOpcode() == Opcodes.INVOKESTATIC && (mi.owner.equals("net/minecraft/block/Block") || mi.owner.equals("net/minecraft/item/Item"))) {
                        MethodNode target = srgNodes.get(mi.owner).methods.stream().filter(x -> x.name.equals(mi.name) && x.desc.equals(mi.desc)).findFirst().orElse(null);
                        if (target != null && (target.access & Opcodes.ACC_PRIVATE) != 0) {
                            todo.add(new String[] {mi.owner, mi.name, mi.desc});
                            mi.name = (mi.owner.endsWith("Block") ? "block_" : "item_") + mi.name;
                            mi.owner = reg.name;
                        }
                    }
                } else if (insn instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC) {
                    // the item registration reads the game's block registry (its item blocks wrap the shim's blocks): only each method's own
                    // registry moves
                    if (key.startsWith("net/minecraft/block/Block.") && f.owner.equals("net/minecraft/block/Block") && f.name.equals("field_149771_c")) {
                        f.owner = reg.name;
                        f.name = "blocks";
                        f.desc = blocksDesc;
                    } else if (f.owner.equals("net/minecraft/item/Item") && f.name.equals("field_150901_e")) {
                        f.owner = reg.name;
                        f.name = "items";
                        f.desc = itemsDesc;
                    }
                }
            }
            m.localVariables = null;
            outMethods.add(m);
        }
        reg.methods.addAll(outMethods);

        // run(): fresh registries, then the two registrations
        MethodNode run = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        InsnList c = run.instructions;
        c.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "create", "()Ljava/lang/Object;", false));
        c.add(new FieldInsnNode(Opcodes.PUTSTATIC, reg.name, "blocks", blocksDesc));
        c.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "create", "()Ljava/lang/Object;", false));
        c.add(new FieldInsnNode(Opcodes.PUTSTATIC, reg.name, "items", itemsDesc));
        c.add(new MethodInsnNode(Opcodes.INVOKESTATIC, reg.name, "block_func_149671_p", "()V", false));
        c.add(new MethodInsnNode(Opcodes.INVOKESTATIC, reg.name, "item_func_150900_l", "()V", false));
        c.add(new InsnNode(Opcodes.RETURN));
        reg.methods.add(run);

        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        reg.methods.add(init);
        return write(reg);
    }

    /**
     * lcoracle/OracleMod: an empty 1.7.10 {@code @Mod} (id lcoracle), so the loader recognises the jar as a 1.7.10 mod and translates it
     * (a jar with no FML reference at all is not a legacy mod to it).
     */
    static byte[] modClass() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PREFIX + "OracleMod", null, "java/lang/Object", null);
        var av = cw.visitAnnotation("Lcpw/mods/fml/common/Mod;", true);
        av.visit("modid", "lcoracle");
        av.visit("name", "Vanilla 1.7.10 oracle (test only)");
        av.visit("version", "1");
        av.visitEnd();
        var mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /**
     * A chained setter on an oracle object (new ItemFood(..).setPotionEffect(..).setUnlocalizedName(..)) returns {@code this} under its 1.7.10
     * return type: cast the result to the oracle class so the next call on it verifies.
     */
    static void castResult(MethodNode m, MethodInsnNode mi, java.util.function.Predicate<String> moves) {
        Type ret = Type.getReturnType(mi.desc);
        if (ret.getSort() == Type.OBJECT && moves.test(ret.getInternalName())) {
            m.instructions.insert(mi, new TypeInsnNode(Opcodes.CHECKCAST, oracle(ret.getInternalName())));
        }
    }

    static byte[] write(ClassNode node) {
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn : m.instructions.toArray()) if (insn instanceof FrameNode) m.instructions.remove(insn);
        }
        // stack map frames from 1.7.10's own hierarchy (oracle classes under their copies): the loader may raise the class file version
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
            @Override
            protected String getCommonSuperClass(String a, String b) {
                if (isInterface(a) || isInterface(b)) return "java/lang/Object";
                List<String> chain = new ArrayList<>();
                for (String c = a; c != null; c = superOf(c)) chain.add(c);
                for (String c = b; c != null; c = superOf(c)) if (chain.contains(c)) return c;
                return "java/lang/Object";
            }
        };
        node.accept(w);
        return w.toByteArray();
    }

    /** Super class in the oracle's world: copies under lcoracle/ extend the copy of their 1.7.10 super where there is one. */
    static String superOf(String c) {
        if (c.equals("java/lang/Object")) return null;
        if (c.startsWith(PREFIX)) {
            String orig = c.substring(PREFIX.length());
            String full = selected.stream().filter(x -> oracle(x).equals(c)).findFirst().orElse(null);
            if (full == null) full = inners.stream().filter(x -> oracle(x).equals(c)).findFirst().orElse(null);
            if (full == null) return "java/lang/Object";
            String sup = origSuper.get(full);
            return selected.contains(sup) ? oracle(sup) : sup;
        }
        if (origSuper.containsKey(c)) return origSuper.get(c);
        try {
            Class<?> k = Class.forName(c.replace('/', '.'), false, ClassLoader.getSystemClassLoader());
            return k.getSuperclass() == null ? null : k.getSuperclass().getName().replace('.', '/');
        } catch (ClassNotFoundException e) {
            return "java/lang/Object";
        }
    }

    static boolean isInterface(String c) {
        if (c.startsWith(PREFIX)) return false;
        ClassNode n = srgNodes.get(c);
        if (n != null) return (n.access & Opcodes.ACC_INTERFACE) != 0;
        try {
            return Class.forName(c.replace('/', '.'), false, ClassLoader.getSystemClassLoader()).isInterface();
        } catch (ClassNotFoundException e) {
            return c.startsWith("com/google/"); // Guava's collection types the game uses are interfaces
        }
    }
}
