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
 * Builds the vanilla 1.12.2 oracle: the real game's block, item and tile entity classes as a 1.12.2 test mod (an empty @Mod, id lcoracle1122)
 * that the loader translates like any mod, so the server self test (OracleSelfTest1122) can ask them and the shim's vanilla objects the same
 * questions and log where they differ. The 1.12.2 counterpart of BuildOracle.java (same design; read that one first).
 *
 * <ul>
 * <li>The client jar is remapped from notch to SRG names with MCP's joined.tsrg, members looked up along the class hierarchy.</li>
 * <li>Every class {@code net/minecraft/block/Block*}, {@code net/minecraft/item/Item*} and {@code net/minecraft/tileentity/TileEntity*}
 * below its base is copied to {@code lcoracle1122/...} with its inner classes, enums included (1.12.2's state properties need the real
 * BlockStone.EnumType, and every copy and the registration point at the copied ones). Only
 * what makes the copy the real class moves with it (its name, a copied superclass, construction of copies, members reached through
 * {@code this}, its own statics such as its state properties).</li>
 * <li>{@code lcoracle1122/Registry.run()} runs 1.12.2's own Block.registerBlocks and Item.registerItems (and the static helpers they call that
 * are private or touch the registries) into registries of its own (OracleRegistry1122 stores): the block registry, the item registry,
 * Item.BLOCK_TO_ITEM and Block.BLOCK_STATE_IDS all point at the oracle's own objects, never at the game's. The anonymous classes the item
 * registration constructs (ItemMultiTexture mappers) are copied too.</li>
 * </ul>
 *
 * usage (tools/dev/oracle/build_oracle_1122.sh): java -cp asm:asm-tree:asm-analysis:asm-commons BuildOracle1122.java client-1.12.2.jar joined.tsrg out.jar
 */
public class BuildOracle1122 {
    static final Map<String, String> classes = new HashMap<>();          // notch -> srg
    static final Map<String, String> fields = new HashMap<>();           // notchOwner/name -> srg name
    static final Map<String, String> methods = new HashMap<>();          // notchOwner/name desc -> srg name
    static final Map<String, ClassNode> notchNodes = new HashMap<>();
    static final Map<String, ClassNode> srgNodes = new HashMap<>();
    static final Set<String> selected = new TreeSet<>();
    /** 1.12.2's super classes, before relocate renames the copies' supers. */
    static final Map<String, String> origSuper = new HashMap<>();
    /** Inner classes of the copies (dispenser behaviours, ItemMultiTexture.Mapper), copied with them. */
    static final Set<String> inners = new TreeSet<>();
    /** Anonymous classes of Block/Item that the registration constructs (ItemMultiTexture mappers), copied for the Registry. */
    static final Set<String> registryInners = new TreeSet<>();
    static final String PREFIX = "lcoracle1122/";
    /** The runtime's collector for the oracle's registries (the shim's registries are read-only views of the modern game's). */
    static final String HELPER = "org/kylebeep/legacyconnector/v1_12_2/OracleRegistry1122";
    static final Set<String> REGISTRY_TYPES = Set.of("net/minecraft/util/registry/RegistryNamespaced", "net/minecraft/util/registry/RegistrySimple",
            "net/minecraft/util/registry/RegistryNamespacedDefaultedByKey", "net/minecraft/util/registry/IRegistry",
            "net/minecraft/util/registry/RegistryDefaulted");
    /** SRG registry methods (1.12.2) to the collector's methods. */
    static final Map<String, String> REGISTRY_CALLS = Map.ofEntries(Map.entry("func_177775_a", "add"), Map.entry("func_82595_a", "put"),
            Map.entry("func_82594_a", "get"), Map.entry("func_177774_c", "nameOf"), Map.entry("func_148757_b", "idOf"),
            Map.entry("func_148754_a", "byId"), Map.entry("func_148741_d", "contains"), Map.entry("func_148742_b", "keys"),
            Map.entry("iterator", "iterator"), Map.entry("func_177776_a", "validate"), Map.entry("func_186801_a", "random"));
    static final String BLOCK = "net/minecraft/block/Block", ITEM = "net/minecraft/item/Item";
    /** 1.12.2's holders of the vanilla blocks and items: a copy's read of one gets the oracle's object (OracleRegistry1122.twin). */
    static final Set<String> VANILLA_CONSTANTS = Set.of("net/minecraft/init/Blocks", "net/minecraft/init/Items");
    static int twins;
    /** Block.REGISTRY, Block.BLOCK_STATE_IDS, Item.REGISTRY, Item.BLOCK_TO_ITEM (SRG). */
    static final String BLOCK_REGISTRY = "field_149771_c", STATE_IDS = "field_176229_d", ITEM_REGISTRY = "field_150901_e", BLOCK_TO_ITEM = "field_179220_a";
    static final String REGISTER_BLOCKS = "func_149671_p", REGISTER_ITEMS = "func_150900_l";

    public static void main(String[] args) throws Exception {
        // TSRG: "notch srg" class lines; member lines start with a tab: "\tnotch srgname" (field) or "\tnotch notchDesc srgname" (method)
        String owner = null;
        for (String line : Files.readAllLines(Path.of(args[1]))) {
            if (line.isBlank() || line.startsWith("#")) continue;
            if (line.charAt(0) != '\t') {
                String[] p = line.trim().split(" ");
                owner = p[0];
                classes.put(p[0], p[1]);
                continue;
            }
            String[] p = line.trim().split(" ");
            if (p.length == 2) fields.put(owner + "/" + p[0], p[1]);
            else if (p.length == 3) methods.put(owner + "/" + p[0] + " " + p[1], p[2]);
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
            if (name.startsWith("net/minecraft/block/Block") && !simple.equals("Block")) selected.add(name);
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
            // enums too (BlockStone.EnumType, TileEntityStructure.Mode): 1.12.2's state properties need the real ones (a PropertyEnum takes
            // only IStringSerializable values), and every copy and the registration name the copies
            if (d > 0 && selected.contains(name.substring(0, d))) inners.add(name);
        }
        int lambdas = 0;
        for (String name : selected) {
            ClassNode node = srgNodes.get(name);
            lambdas += relocate(node);
            linkInners(node, name);
            out.put(oracle(name) + ".class", write(relinkInners(node)));
        }
        for (String name : inners) out.put(oracle(name) + ".class", write(copyInner(name)));
        out.put(PREFIX + "Registry.class", registry());
        for (String name : registryInners) out.put(oracle(name) + ".class", write(copyRegistryInner(name)));
        out.put(PREFIX + "OracleMod.class", modClass());
        System.out.println("oracle 1.12.2: " + (out.size() - 2) + " classes (" + selected.size() + " copies, " + inners.size() + " inner, "
                + registryInners.size() + " registration helpers; " + lambdas + " lambda handles relinked, " + twins + " vanilla constant reads to oracle twins) -> " + args[2]);
        repair(out);
        int bad = verify(out);
        try (JarOutputStream jar = new JarOutputStream(new FileOutputStream(args[2]))) {
            for (var e : out.entrySet()) {
                jar.putNextEntry(new JarEntry(e.getKey()));
                jar.write(e.getValue());
                jar.closeEntry();
            }
        }
        if (bad > 0) System.out.println("oracle 1.12.2: " + bad + " method(s) fail verification (above); the game will reject their classes");
    }

    /** Verifies every generated method the way the JVM will (1.12.2's hierarchy, the copies under their originals); prints failures. */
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
     * Makes every generated method verifiable (see BuildOracle.repair): getItemFromBlock/getBlockFromItem go to the collector, a setter
     * returning {@code this} under its 1.12.2 type returns the copy, and a method that still hands the copy to game code typed with the
     * original class throws. Prints what it changed.
     */
    static void repair(Map<String, byte[]> out) {
        Map<String, ClassNode> nodes = new LinkedHashMap<>();
        for (var e : out.entrySet()) {
            ClassNode cn = new ClassNode();
            new ClassReader(e.getValue()).accept(cn, ClassReader.SKIP_FRAMES);
            nodes.put(e.getKey(), cn);
        }
        int redirected = 0;
        for (ClassNode cn : nodes.values()) {
            for (MethodNode m : cn.methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (!(insn instanceof MethodInsnNode mi) || mi.getOpcode() != Opcodes.INVOKESTATIC) continue;
                    if (mi.owner.equals(ITEM) && mi.name.equals("func_150898_a") && mi.desc.equals("(Lnet/minecraft/block/Block;)Lnet/minecraft/item/Item;")) {
                        mi.owner = HELPER;
                        mi.name = "itemOf";
                        mi.desc = "(Ljava/lang/Object;)Lnet/minecraft/item/Item;";
                        redirected++;
                    } else if (mi.owner.equals(BLOCK) && mi.name.equals("func_149634_a") && mi.desc.equals("(Lnet/minecraft/item/Item;)Lnet/minecraft/block/Block;")) {
                        mi.owner = HELPER;
                        mi.name = "blockOf";
                        mi.desc = "(Ljava/lang/Object;)Lnet/minecraft/block/Block;";
                        redirected++;
                    }
                }
            }
        }
        System.out.println("  getItemFromBlock/getBlockFromItem calls answered by the oracle's registries: " + redirected);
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
            }
        }
        for (var e : nodes.entrySet()) out.put(e.getKey(), write(e.getValue()));
    }

    static boolean subclassOf(String c, String ancestor) {
        for (String x = c; x != null; x = superOf(x)) if (x.equals(ancestor)) return true;
        return false;
    }

    /** The JVM's verdict on a method, with 1.12.2's hierarchy and the oracle classes under their copies; null when it verifies. */
    static String verifyError(ClassNode cn, MethodNode m) {
        if ((m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) return null;
        Analyzer<BasicValue> a = new Analyzer<>(new SimpleVerifier(Opcodes.ASM9, Type.getObjectType(cn.name), Type.getObjectType(cn.superName), null,
                (cn.access & Opcodes.ACC_INTERFACE) != 0) {
            @Override
            protected boolean isInterface(Type t) {
                return BuildOracle1122.isInterface(t.getInternalName());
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
            if (c.equals(BLOCK) || c.equals(ITEM) || c.equals("net/minecraft/tileentity/TileEntity")) return true;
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

    /** Every copied inner class (and registration helper) to its oracle name. */
    static Map<String, String> allInners() {
        Map<String, String> map = new HashMap<>();
        for (String in : inners) map.put(in, oracle(in));
        for (String in : registryInners) map.put(in, oracle(in));
        return map;
    }

    static void detach(ClassNode copy) {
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
    }

    /** An inner class of a copy, under the oracle name, with its outer class (this$0, accessors, constructor arguments) the copy. */
    static ClassNode copyInner(String name) {
        ClassNode copy = new ClassNode();
        Map<String, String> map = allInners();
        map.putAll(innerMap(name.substring(0, name.indexOf('$'))));
        srgNodes.get(name).accept(new ClassRemapper(copy, new SimpleRemapper(map)));
        detach(copy);
        return copy;
    }

    /** A copy with every reference to a copied inner class (another copy's enum: BlockPlanks.EnumType in BlockOldLog) pointing at the copy. */
    static ClassNode relinkInners(ClassNode node) {
        ClassNode out = new ClassNode();
        node.accept(new ClassRemapper(out, new SimpleRemapper(allInners())));
        return out;
    }

    /**
     * An anonymous class of Block/Item the registration constructs (an ItemMultiTexture.Mapper), under the oracle name: the copied inner
     * classes it implements or names are the copies (the oracle ItemMultiTexture takes the oracle Mapper).
     */
    static ClassNode copyRegistryInner(String name) {
        ClassNode copy = new ClassNode();
        srgNodes.get(name).accept(new ClassRemapper(copy, new SimpleRemapper(allInners())));
        detach(copy);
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
        // the copy's own methods and fields typed with its inner classes (ItemMultiTexture's Mapper constructor argument and field)
        for (MethodNode m : node.methods) {
            m.desc = r.mapMethodDesc(m.desc);
            m.signature = null;
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode mi && (mi.owner.equals(oracle(outer)) || selected.contains(mi.owner) || mi.owner.startsWith(PREFIX))) mi.desc = r.mapMethodDesc(mi.desc);
                else if (insn instanceof FieldInsnNode f && (f.owner.equals(oracle(outer)) || f.owner.startsWith(PREFIX))) f.desc = r.mapDesc(f.desc);
            }
        }
        for (FieldNode f : node.fields) {
            f.desc = r.mapDesc(f.desc);
            f.signature = null;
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

    /** Relocates a copy (see BuildOracle.relocate); also relinks lambda handles to the copy's own methods. Returns the handles relinked. */
    static int relocate(ClassNode node) throws AnalyzerException {
        String self = node.name;
        int lambdas = 0;
        ThisInterpreter.current = node;
        for (MethodNode m : node.methods) {
            boolean[] thisRecv = receivers(self, m);
            // a synthetic accessor (access$000) reads its outer object's members for an inner class: that object is the copy too
            if ((m.access & Opcodes.ACC_SYNTHETIC) != 0 && (m.access & Opcodes.ACC_STATIC) != 0 && m.name.startsWith("access$")) Arrays.fill(thisRecv, true);
            int i = 0;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                int idx = i++;
                if (insn instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && selected.contains(t.desc)) {
                    t.desc = oracle(t.desc);
                } else if (insn instanceof TypeInsnNode t && t.getOpcode() == Opcodes.CHECKCAST && ownChain(node, t.desc)) {
                    // (BlockSlab) state.getBlock(): the block of the copy's own state is a copy (the interpreter counts the value as one)
                    t.desc = oracle(t.desc);
                } else if (insn instanceof TypeInsnNode t && t.getOpcode() == Opcodes.INSTANCEOF && ownChain(node, t.desc)) {
                    // a copy or the game's class: obj -> (obj instanceof copy) | (obj instanceof game class)
                    InsnList either = new InsnList();
                    either.add(new InsnNode(Opcodes.DUP));
                    either.add(new TypeInsnNode(Opcodes.INSTANCEOF, oracle(t.desc)));
                    either.add(new InsnNode(Opcodes.SWAP));
                    either.add(new TypeInsnNode(Opcodes.INSTANCEOF, t.desc));
                    either.add(new InsnNode(Opcodes.IOR));
                    m.instructions.insert(t, either);
                    m.instructions.remove(t);
                } else if (insn instanceof MethodInsnNode mi) {
                    if (mi.getOpcode() == Opcodes.INVOKESPECIAL && selected.contains(mi.owner)) {
                        if (mi.name.equals("<init>") || thisRecv[idx]) mi.owner = oracle(mi.owner);
                        else mi.setOpcode(Opcodes.INVOKEVIRTUAL); // a private method of another object: asked of that object's class
                    }
                    else if (mi.getOpcode() == Opcodes.INVOKESTATIC && ownChain(node, mi.owner)) mi.owner = oracle(mi.owner);
                    else if (mi.getOpcode() == Opcodes.INVOKEVIRTUAL && ownChain(node, mi.owner) && thisRecv[idx]) mi.owner = oracle(mi.owner);
                } else if (insn instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC && VANILLA_CONSTANTS.contains(f.owner)
                        && f.desc.startsWith("L")) {
                    // Blocks.LAPIS_ORE / Items.DYE: 1.12.2's code compares itself with these (BlockOre: this == Blocks.LAPIS_ORE ? dye : ...);
                    // read in a copy they must be the oracle's object of that name, or every such answer is the "other block" branch
                    InsnList twin = new InsnList();
                    twin.add(new LdcInsnNode(Type.getType(f.desc)));
                    twin.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "twin", "(Ljava/lang/Object;Ljava/lang/Class;)Ljava/lang/Object;", false));
                    twin.add(new TypeInsnNode(Opcodes.CHECKCAST, Type.getType(f.desc).getInternalName()));
                    m.instructions.insert(f, twin);
                    twins++;
                } else if (insn instanceof FieldInsnNode f) {
                    boolean isStatic = f.getOpcode() == Opcodes.GETSTATIC || f.getOpcode() == Opcodes.PUTSTATIC;
                    if (ownChain(node, f.owner) && (isStatic || thisRecv[idx])) f.owner = oracle(f.owner);
                } else if (insn instanceof InvokeDynamicInsnNode id) {
                    // a lambda's body is a private method of the class itself: point the handle at the copy
                    for (int k = 0; k < id.bsmArgs.length; k++) {
                        if (id.bsmArgs[k] instanceof Handle h && h.getOwner().equals(self)) {
                            id.bsmArgs[k] = new Handle(h.getTag(), oracle(self), h.getName(), h.getDesc(), h.isInterface());
                            lambdas++;
                        }
                    }
                }
            }
        }
        node.name = oracle(self);
        // 1.12.2's registration called these constructors from their own package; lcoracle1122/Registry is in another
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
        return lambdas;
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
        /** The copy being relocated: a cast to a class of its own chain yields a copy. */
        static ClassNode current;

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
                case Opcodes.CHECKCAST -> value.isThis || current != null && ownChain(current, ((TypeInsnNode) insn).desc) ? new ThisValue(1, true) : value;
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
            return new ThisValue(1, false);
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

    /** Whether a static method of Block/Item reads or writes the class's registries (so the oracle needs its own copy). */
    static boolean touchesRegistries(String owner, MethodNode m) {
        for (AbstractInsnNode insn : m.instructions) {
            if (insn instanceof FieldInsnNode f && f.owner.equals(owner) && (f.getOpcode() == Opcodes.GETSTATIC || f.getOpcode() == Opcodes.PUTSTATIC)
                    && Set.of(BLOCK_REGISTRY, STATE_IDS, ITEM_REGISTRY, BLOCK_TO_ITEM).contains(f.name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * lcoracle1122/Registry: 1.12.2's Block.registerBlocks and Item.registerItems (and the static helpers of the same class they call that are
     * private or touch the registries: registerBlock, registerItem, registerItemBlock) copied into static methods. The block registry,
     * Block.BLOCK_STATE_IDS, the item registry and Item.BLOCK_TO_ITEM are fields of the Registry; registry calls go to the collector.
     */
    static byte[] registry() {
        ClassNode reg = new ClassNode();
        reg.version = Opcodes.V1_8;
        reg.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER;
        reg.name = PREFIX + "Registry";
        reg.superName = "java/lang/Object";
        String objDesc = "Ljava/lang/Object;", stateIdsDesc = "Lnet/minecraft/util/ObjectIntIdentityMap;", mapDesc = "Ljava/util/Map;";
        reg.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "blocks", objDesc, null, null));
        reg.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "items", objDesc, null, null));
        reg.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "stateIds", stateIdsDesc, null, null));
        reg.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "blockToItem", mapDesc, null, null));

        Map<String, String> copied = new LinkedHashMap<>();
        Deque<String[]> todo = new ArrayDeque<>();
        todo.add(new String[] {BLOCK, REGISTER_BLOCKS, "()V"});
        todo.add(new String[] {ITEM, REGISTER_ITEMS, "()V"});
        List<MethodNode> outMethods = new ArrayList<>();
        int registryCalls = 0;
        while (!todo.isEmpty()) {
            String[] t = todo.poll();
            String key = t[0] + "." + t[1] + t[2];
            if (copied.containsKey(key)) continue;
            String newName = prefixOf(t[0]) + t[1] + "_" + Integer.toHexString(t[2].hashCode());
            copied.put(key, newName);
            MethodNode src = srgNodes.get(t[0]).methods.stream().filter(m -> m.name.equals(t[1]) && m.desc.equals(t[2])).findFirst().orElseThrow();
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, newName, src.desc, null, null);
            src.accept(m);
            m.name = newName;
            m.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
            m.signature = null;
            boolean blockSide = t[0].equals(BLOCK);
            // Every object the block registration touches is an oracle block (it creates them and reads its own registry and the copies'
            // state properties); the item registration creates oracle items around the game's blocks (Blocks.*): there only item classes move.
            java.util.function.Predicate<String> moves = o -> selected.contains(o) && (blockSide || o.startsWith("net/minecraft/item/"));
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof TypeInsnNode ti && ti.getOpcode() == Opcodes.NEW && selected.contains(ti.desc)) {
                    ti.desc = oracle(ti.desc);
                } else if (insn instanceof TypeInsnNode ti && ti.getOpcode() == Opcodes.NEW && isRegistrationInner(ti.desc)) {
                    registryInners.add(ti.desc);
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
                        if (to == null) throw new IllegalStateException("registry call without a collector method: " + mi.owner + "." + mi.name + mi.desc);
                        mi.setOpcode(Opcodes.INVOKESTATIC);
                        mi.owner = HELPER;
                        mi.name = to;
                        mi.desc = "(Ljava/lang/Object;" + mi.desc.substring(1);
                        mi.itf = false;
                        registryCalls++;
                    } else if (mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.name.equals("<init>") && selected.contains(mi.owner)) {
                        mi.owner = oracle(mi.owner);
                    } else if (mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.name.equals("<init>") && registryInners.contains(mi.owner)) {
                        mi.owner = oracle(mi.owner);
                    } else if (mi.getOpcode() == Opcodes.INVOKESTATIC && mi.owner.equals(t[0])) {
                        MethodNode target = srgNodes.get(mi.owner).methods.stream().filter(x -> x.name.equals(mi.name) && x.desc.equals(mi.desc)).findFirst().orElse(null);
                        if (target != null && ((target.access & Opcodes.ACC_PRIVATE) != 0 || touchesRegistries(mi.owner, target))) {
                            todo.add(new String[] {mi.owner, mi.name, mi.desc});
                            mi.name = prefixOf(mi.owner) + mi.name + "_" + Integer.toHexString(mi.desc.hashCode());
                            mi.owner = reg.name;
                        }
                    } else if (mi.getOpcode() == Opcodes.INVOKESTATIC && moves.test(mi.owner)) {
                        mi.owner = oracle(mi.owner); // a copy's own static helper (BlockFlowerPot..., the copies' statics)
                    }
                } else if (insn instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.GETSTATIC || f.getOpcode() == Opcodes.PUTSTATIC)) {
                    if (blockSide && f.owner.equals(BLOCK) && f.name.equals(BLOCK_REGISTRY)) {
                        f.owner = reg.name;
                        f.name = "blocks";
                        f.desc = objDesc;
                    } else if (blockSide && f.owner.equals(BLOCK) && f.name.equals(STATE_IDS)) {
                        // the GAME's state ids must never hold an oracle state: the oracle numbers its states in a map of its own
                        f.owner = reg.name;
                        f.name = "stateIds";
                        f.desc = stateIdsDesc;
                    } else if (f.owner.equals(ITEM) && f.name.equals(ITEM_REGISTRY)) {
                        f.owner = reg.name;
                        f.name = "items";
                        f.desc = objDesc;
                    } else if (f.owner.equals(ITEM) && f.name.equals(BLOCK_TO_ITEM)) {
                        f.owner = reg.name;
                        f.name = "blockToItem";
                        f.desc = mapDesc;
                    } else if (moves.test(f.owner)) {
                        // a copy's own static (BlockPlanks.VARIANT): the oracle block's states only know the copy's properties
                        f.owner = oracle(f.owner);
                    } else if (f.owner.equals(t[0]) && f.getOpcode() == Opcodes.GETSTATIC && privateStatic(f.owner, f.name)) {
                        // a private constant of Block/Item (Block.AIR_ID): no API, so the Registry keeps its own, made as 1.12.2 made it
                        String field = prefixOf(f.owner) + f.name;
                        if (privateStatics.putIfAbsent(field, new String[] {f.owner, f.name, f.desc}) == null) {
                            reg.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, field, f.desc, null, null));
                        }
                        f.owner = reg.name;
                        f.name = field;
                    }
                }
            }
            m.localVariables = null;
            outMethods.add(m);
        }
        reg.methods.addAll(outMethods);
        System.out.println("  registration: " + copied.size() + " methods copied (" + String.join(", ", copied.keySet()) + "), " + registryCalls + " registry calls collected");

        MethodNode run = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        InsnList c = run.instructions;
        for (var e : privateStatics.entrySet()) {
            c.add(initializer(e.getValue()[0], e.getValue()[1]));
            c.add(new FieldInsnNode(Opcodes.PUTSTATIC, reg.name, e.getKey(), e.getValue()[2]));
        }
        if (!privateStatics.isEmpty()) System.out.println("  private constants of Block/Item the registration reads, made again: " + privateStatics.keySet());
        c.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "create", "()Ljava/lang/Object;", false));
        c.add(new FieldInsnNode(Opcodes.PUTSTATIC, reg.name, "blocks", objDesc));
        c.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "create", "()Ljava/lang/Object;", false));
        c.add(new FieldInsnNode(Opcodes.PUTSTATIC, reg.name, "items", objDesc));
        c.add(new TypeInsnNode(Opcodes.NEW, "net/minecraft/util/ObjectIntIdentityMap"));
        c.add(new InsnNode(Opcodes.DUP));
        c.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "net/minecraft/util/ObjectIntIdentityMap", "<init>", "()V", false));
        c.add(new FieldInsnNode(Opcodes.PUTSTATIC, reg.name, "stateIds", stateIdsDesc));
        c.add(new TypeInsnNode(Opcodes.NEW, "java/util/HashMap"));
        c.add(new InsnNode(Opcodes.DUP));
        c.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/util/HashMap", "<init>", "()V", false));
        c.add(new FieldInsnNode(Opcodes.PUTSTATIC, reg.name, "blockToItem", mapDesc));
        c.add(new MethodInsnNode(Opcodes.INVOKESTATIC, reg.name, copied.get(BLOCK + "." + REGISTER_BLOCKS + "()V"), "()V", false));
        c.add(new MethodInsnNode(Opcodes.INVOKESTATIC, reg.name, copied.get(ITEM + "." + REGISTER_ITEMS + "()V"), "()V", false));
        c.add(new InsnNode(Opcodes.RETURN));
        reg.methods.add(run);

        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        reg.methods.add(init);
        // the copies' inner classes (ItemMultiTexture.Mapper) in constructor descriptors and casts are the copies
        ClassNode linked = new ClassNode();
        reg.accept(new ClassRemapper(linked, new SimpleRemapper(allInners())));
        return write(linked);
    }

    /** Private statics of Block/Item the registration reads (Registry field -> owner, name, desc). */
    static final Map<String, String[]> privateStatics = new LinkedHashMap<>();

    static boolean privateStatic(String owner, String name) {
        for (FieldNode f : srgNodes.get(owner).fields) {
            if (f.name.equals(name)) return (f.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) == (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC);
        }
        return false;
    }

    /**
     * The instructions of the owner's static initializer that compute the field's value (those after the previous PUTSTATIC up to the one of
     * the field), when they are a plain constant construction (NEW, DUP, constants, a constructor or static factory); fails otherwise.
     */
    static InsnList initializer(String owner, String name) {
        MethodNode clinit = srgNodes.get(owner).methods.stream().filter(m -> m.name.equals("<clinit>")).findFirst().orElseThrow();
        List<AbstractInsnNode> run = new ArrayList<>();
        for (AbstractInsnNode insn : clinit.instructions) {
            if (insn instanceof FieldInsnNode f && f.getOpcode() == Opcodes.PUTSTATIC) {
                if (f.owner.equals(owner) && f.name.equals(name)) {
                    InsnList out = new InsnList();
                    Map<LabelNode, LabelNode> labels = new HashMap<>();
                    for (AbstractInsnNode x : run) {
                        if (x instanceof LabelNode || x instanceof LineNumberNode || x instanceof FrameNode) continue;
                        boolean plain = x.getOpcode() == Opcodes.NEW || x.getOpcode() == Opcodes.DUP || x instanceof LdcInsnNode || x instanceof IntInsnNode
                                || x.getOpcode() >= Opcodes.ACONST_NULL && x.getOpcode() <= Opcodes.DCONST_1
                                || x instanceof MethodInsnNode mi && (mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.name.equals("<init>") || mi.getOpcode() == Opcodes.INVOKESTATIC && !mi.owner.equals(owner));
                        if (!plain) throw new IllegalStateException("initializer of " + owner + "." + name + " is not a plain construction: " + x.getOpcode());
                        out.add(x.clone(labels));
                    }
                    return out;
                }
                run.clear();
            } else {
                run.add(insn);
            }
        }
        throw new IllegalStateException("no initializer for " + owner + "." + name);
    }

    static String prefixOf(String owner) {
        return owner.equals(BLOCK) ? "block_" : "item_";
    }

    /** An anonymous (non-enum) inner class of Block or Item. */
    static boolean isRegistrationInner(String name) {
        if (!name.startsWith(BLOCK + "$") && !name.startsWith(ITEM + "$")) return false;
        ClassNode n = srgNodes.get(name);
        return n != null && (n.access & Opcodes.ACC_ENUM) == 0;
    }

    /**
     * lcoracle1122/OracleMod: an empty 1.12.2 {@code @Mod} (id lcoracle1122, acceptedMinecraftVersions [1.12.2]), so the loader recognises the
     * jar as a 1.12.2 mod and translates it.
     */
    static byte[] modClass() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PREFIX + "OracleMod", null, "java/lang/Object", null);
        var av = cw.visitAnnotation("Lnet/minecraftforge/fml/common/Mod;", true);
        av.visit("modid", "lcoracle1122");
        av.visit("name", "Vanilla 1.12.2 oracle (test only)");
        av.visit("version", "1");
        av.visit("acceptedMinecraftVersions", "[1.12.2]");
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

    /** A chained setter on an oracle object returns {@code this} under its 1.12.2 type: cast the result to the copy so the next call verifies. */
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

    /** The original (net/minecraft) class of an oracle name, or null. */
    static String original(String c) {
        if (!c.startsWith(PREFIX)) return null;
        String full = "net/minecraft/" + c.substring(PREFIX.length());
        return selected.contains(full) || inners.contains(full) || registryInners.contains(full) ? full : null;
    }

    /** Super class in the oracle's world: copies extend the copy of their 1.12.2 super where there is one. */
    static String superOf(String c) {
        if (c.equals("java/lang/Object")) return null;
        if (c.startsWith(PREFIX)) {
            String full = original(c);
            if (full == null) return "java/lang/Object";
            String sup = origSuper.get(full);
            return selected.contains(sup) || inners.contains(sup) || registryInners.contains(sup) ? oracle(sup) : sup;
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
        if (c.startsWith(PREFIX)) {
            String full = original(c);
            return full != null && (srgNodes.get(full).access & Opcodes.ACC_INTERFACE) != 0;
        }
        ClassNode n = srgNodes.get(c);
        if (n != null) return (n.access & Opcodes.ACC_INTERFACE) != 0;
        try {
            return Class.forName(c.replace('/', '.'), false, ClassLoader.getSystemClassLoader()).isInterface();
        } catch (ClassNotFoundException e) {
            return c.startsWith("com/google/"); // Guava's collection types the game uses are interfaces
        }
    }
}
