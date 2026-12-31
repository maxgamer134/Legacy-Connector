package org.kylebeep.legacyconnector.loader.shim;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InnerClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Build-time step over the compiled shim ({@code legacyconnector/**}): every field, non-private method and class becomes public,
 * and methods/classes lose {@code final}. Legacy mods were routinely built with FML access transformers that did
 * exactly this to Minecraft classes, and the shim lives in another module, so a protected member called from a mod
 * would otherwise fail with IllegalAccessError. Private members (runtime internals) are untouched.
 *
 * <p>usage: {@code ShimAccessWidener [--only <list file>] <classes dir>...}; with {@code --only}, just the classes the file lists (paths relative
 * to the classes dir, one per line) are widened, for a build that copied only the classes javac rewrote. The result is the same as a full run's:
 * each class is widened from its own bytes, and a superclass read for its constructors gives the same answer widened or not.</p>
 */
public final class ShimAccessWidener {
    private ShimAccessWidener() {}

    /** Enums of the layer outside the shim that mods add constants to; build.gradle's widenShimClasses names them too. */
    static final List<String> EXTENDED_ENUMS = List.of("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyEnchantmentCategory.class");

    /** Opens the values arrays of {@link #EXTENDED_ENUMS} under a classes dir; how many changed. */
    static int openExtendedEnums(Path classes) throws IOException {
        int opened = 0;
        for (String name : EXTENDED_ENUMS) {
            Path p = classes.resolve(name);
            if (!Files.isRegularFile(p)) continue;
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(p)).accept(node, 0);
            if (!EnumValuesField.open(node)) continue;
            ClassWriter cw = new ClassWriter(0);
            node.accept(cw);
            Files.write(p, cw.toByteArray());
            opened++;
        }
        return opened;
    }

    public static void main(String[] args) throws IOException {
        int changed = 0;
        int events = 0;
        int instanceBridges = 0;
        java.util.Set<String> only = null;
        if (args.length >= 4 && args[0].equals("--incremental")) {
            only = affected(Files.readAllLines(Path.of(args[1])), Path.of(args[2]), Path.of(args[3]));
            args = new String[] {args[3]};
        } else if (args.length >= 2 && args[0].equals("--only")) {
            only = new java.util.HashSet<>();
            for (String line : Files.readAllLines(Path.of(args[1]))) if (!line.isBlank()) only.add(line.strip().replace('\\', '/'));
            args = java.util.Arrays.copyOfRange(args, 2, args.length);
        }
        for (String dir : args) {
            openExtendedEnums(Path.of(dir));
            Path root = Path.of(dir).resolve("legacyconnector");
            if (!Files.isDirectory(root)) continue;
            List<Path> files;
            try (Stream<Path> walk = Files.walk(root)) {
                files = walk.filter(p -> p.toString().endsWith(".class")).toList();
            }
            if (only != null) {
                java.util.Set<String> wanted = only;
                Path base = Path.of(dir);
                files = files.stream().filter(p -> wanted.contains(base.relativize(p).toString().replace('\\', '/'))).toList();
            }
            java.util.Map<String, java.util.List<org.kylebeep.legacyconnector.loader.synth.LegacyFields.Field>> legacyFields =
                    org.kylebeep.legacyconnector.loader.synth.LegacyFields.byOwner("1.7.10");
            Path classes = Path.of(dir);
            int added = 0;
            for (Path p : files) {
                byte[] in = Files.readAllBytes(p);
                ClassNode node = new ClassNode();
                new ClassReader(in).accept(node, 0);
                int n = addStaticArrays(node);
                n += addLegacyFields(node, legacyFields, classes);
                added += n;
                int ctor = addEventConstructor(node, classes);
                events += ctor;
                n += ctor;
                n += openVanillaPrivates(node);
                int bridges = addInstanceFieldBridges(node);
                instanceBridges += bridges;
                n += bridges;
                if (!widen(node) && n == 0) continue;
                ClassWriter cw = new ClassWriter(0);
                node.accept(cw);
                Files.write(p, cw.toByteArray());
                changed++;
            }
            if (added > 0) System.out.println("Declared " + added + " missing legacy fields on hand-written shim classes");
        }
        if (events > 0) System.out.println("Gave " + events + " shim event classes Forge's public no-arg constructor");
        if (instanceBridges > 0) System.out.println("Gave " + instanceBridges + " virtual shim field accessors an instance form");
        System.out.println("Widened access in " + changed + " shim classes");
    }

    private static final String PREFIX = "legacyconnector/v1_7_10/";

    /**
     * {@code --incremental <names file> <javac classes dir> <widened classes dir>}: the names file lists the class files (paths relative to the
     * classes dirs) that javac changed, added or removed since the last widening, already copied into (or deleted from) the widened dir. Widening a
     * class reads two things besides its own bytes: its superclass chain's constructors (event constructors) and whether the shim class of a legacy
     * field's type exists. So the classes to widen are the changed ones that still exist, every class whose superclass chain passes through a
     * changed name, and every shim class with a legacy field typed with one; those not already copied get their fresh javac bytes first. The
     * result is the set a full run would have produced for them.
     */
    static java.util.Set<String> affected(List<String> lines, Path javacDir, Path outDir) throws IOException {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (String line : lines) {
            String rel = line.strip().replace('\\', '/');
            if (rel.endsWith(".class")) names.add(rel.substring(0, rel.length() - ".class".length()));
        }
        java.util.Map<String, String> superOf = new java.util.HashMap<>();
        Path root = javacDir.resolve("legacyconnector");
        if (Files.isDirectory(root)) {
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path p : walk.filter(f -> f.toString().endsWith(".class")).toList()) {
                    ClassReader r = new ClassReader(Files.readAllBytes(p));
                    superOf.put(r.getClassName(), r.getSuperName());
                }
            }
        }
        java.util.Set<String> out = new java.util.TreeSet<>();
        for (String n : names) if (superOf.containsKey(n)) out.add(n);
        for (String c : superOf.keySet()) {
            String s = superOf.get(c);
            for (int depth = 0; s != null && depth < 64; depth++, s = superOf.get(s)) {
                if (names.contains(s)) { out.add(c); break; }
            }
        }
        var legacy = org.kylebeep.legacyconnector.loader.synth.LegacyFields.byOwner("1.7.10");
        for (var e : legacy.entrySet()) {
            String owner = PREFIX + e.getKey();
            if (!superOf.containsKey(owner)) continue;
            for (var f : e.getValue()) {
                String elem = f.desc().replaceFirst("^\\[+", "");
                if (elem.startsWith("L") && names.contains(PREFIX + elem.substring(1, elem.length() - 1))) { out.add(owner); break; }
            }
        }
        java.util.Set<String> rels = new java.util.HashSet<>();
        java.util.Set<String> copied = new java.util.HashSet<>();
        for (String n : names) copied.add(n);
        for (String c : out) {
            String rel = c + ".class";
            rels.add(rel);
            if (!copied.contains(c)) {
                Path target = outDir.resolve(rel);
                Files.createDirectories(target.getParent());
                Files.copy(javacDir.resolve(rel), target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
        System.out.println("Incremental widening: " + names.size() + " changed name(s), " + out.size() + " class(es) to widen");
        return rels;
    }

    /** Root of the legacy Forge event hierarchy in each shim version ({@code legacyconnector/<version>/...}). */
    private static final String EVENT_ROOT_SUFFIX = "/fml/common/eventhandler/Event";

    /** Per class: super name, whether it declares a no-arg constructor, whether that one is private; null when not a shim class file. */
    private record CtorInfo(String superName, boolean noArg, boolean noArgPrivate) {}

    private static final java.util.Map<String, CtorInfo> CTOR_INFO = new java.util.HashMap<>();

    private static CtorInfo ctorInfo(String name, Path classes) {
        if (name == null || !name.startsWith("legacyconnector/")) return null;
        if (CTOR_INFO.containsKey(name)) return CTOR_INFO.get(name);
        CtorInfo info = null;
        Path file = classes.resolve(name + ".class");
        if (Files.isRegularFile(file)) {
            try {
                ClassNode n = new ClassNode();
                new ClassReader(Files.readAllBytes(file)).accept(n, ClassReader.SKIP_CODE);
                boolean noArg = false, priv = false;
                for (MethodNode m : n.methods) {
                    if (m.name.equals("<init>") && m.desc.equals("()V")) {
                        noArg = true;
                        priv = (m.access & Opcodes.ACC_PRIVATE) != 0;
                    }
                }
                info = new CtorInfo(n.superName, noArg, priv);
            } catch (IOException | RuntimeException e) {
                info = null;
            }
        }
        CTOR_INFO.put(name, info);
        return info;
    }

    private static boolean isEvent(String name, Path classes) {
        for (int depth = 0; name != null && depth < 32; depth++) {
            if (name.startsWith("legacyconnector/") && name.endsWith(EVENT_ROOT_SUFFIX)) return true;
            CtorInfo info = ctorInfo(name, classes);
            if (info == null) return false;
            name = info.superName();
        }
        return false;
    }

    /** True if subclasses can call {@code super()}: a non-private declared no-arg constructor, or one this step generates. */
    private static boolean providesNoArg(String name, Path classes) {
        CtorInfo info = ctorInfo(name, classes);
        if (info == null) return false;
        if (info.noArg()) return !info.noArgPrivate();
        return isEvent(name, classes);
    }

    /**
     * Forge 1.7.10/1.12.2 events all have a public no-arg constructor: Forge's EventBus made one instance per event class to find its
     * listener list, and mods that register listeners themselves do the same ({@code SomeEvent.class.getConstructor().newInstance()}).
     * Shim events without one get a constructor that only calls {@code super()}; fields keep their defaults, which is all such an
     * instance is used for. Inner (non-static) classes are left alone.
     */
    static int addEventConstructor(ClassNode node, Path classes) {
        if ((node.access & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ENUM | Opcodes.ACC_ANNOTATION)) != 0) return 0;
        if (node.name.endsWith(EVENT_ROOT_SUFFIX) || !isEvent(node.superName, classes)) return 0;
        for (MethodNode m : node.methods) if (m.name.equals("<init>") && m.desc.equals("()V")) return 0;
        for (FieldNode f : node.fields) if (f.name.startsWith("this$")) return 0;
        if (!providesNoArg(node.superName, classes)) return 0;
        org.kylebeep.legacyconnector.loader.transform.ForgeEventConstructors.append(node);
        CTOR_INFO.put(node.name, new CtorInfo(node.superName, true, false));
        return 1;
    }

    /**
     * Declares the 1.7.10 fields a hand-written shim class does not have (mods find them by reflection, e.g. through
     * ReflectionHelper). Skipped: names the class already has (also phantom fields served by accessors) and fields
     * whose type is only synthesized (no hand-written class to type them with).
     */
    /**
     * Declares vanilla's literal static arrays the shell class lacks (ItemDye names, flower names), with their
     * values, at the start of the class initialiser.
     */
    static int addStaticArrays(ClassNode node) {
        if (!node.name.startsWith(PREFIX) || (node.access & Opcodes.ACC_INTERFACE) != 0) return 0;
        String legacyOwner = node.name.substring(PREFIX.length()).replace('/', '.');
        var rows = org.kylebeep.legacyconnector.loader.synth.StaticArrays.entriesFor(org.kylebeep.legacyconnector.loader.LegacyVersion.V1_7_10, legacyOwner);
        if (rows.isEmpty()) return 0;
        java.util.Set<String> present = new java.util.HashSet<>();
        for (FieldNode f : node.fields) present.add(f.name);
        org.objectweb.asm.tree.MethodNode init = null;
        for (MethodNode m : node.methods) if (m.name.equals("<clinit>")) init = m;
        org.objectweb.asm.tree.InsnList code = new org.objectweb.asm.tree.InsnList();
        var names = org.kylebeep.legacyconnector.loader.mapping.McpMappings.forVersion(org.kylebeep.legacyconnector.loader.LegacyVersion.V1_7_10);
        int n = 0;
        for (String[] row : rows) {
            String field = row[0], desc = row[1];
            // mods' jars ask by the readable name: under the id the values were out of their reach, beside an empty array with the name
            String name = names.field(field);
            if (present.contains(field) || !present.add(name)) continue;
            org.objectweb.asm.tree.MethodNode tmp = new org.objectweb.asm.tree.MethodNode();
            if (!org.kylebeep.legacyconnector.loader.synth.StaticArrays.push(tmp, org.kylebeep.legacyconnector.loader.LegacyVersion.V1_7_10, legacyOwner,
                    field, desc)) continue;
            node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, desc, null, null));
            code.add(tmp.instructions);
            code.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.PUTSTATIC, node.name, name, desc));
            n++;
        }
        if (n == 0) return 0;
        if (init == null) {
            init = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
            init.instructions.add(code);
            init.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.RETURN));
            init.maxStack = 8;
            node.methods.add(init);
        } else {
            init.instructions.insert(code);
            init.maxStack = Math.max(init.maxStack, 8);
        }
        return n;
    }

    static int addLegacyFields(ClassNode node, java.util.Map<String, java.util.List<org.kylebeep.legacyconnector.loader.synth.LegacyFields.Field>> legacy,
            Path classes) {
        if (!node.name.startsWith(PREFIX) || (node.access & Opcodes.ACC_INTERFACE) != 0) return 0;
        var fields = legacy.get(node.name.substring(PREFIX.length()));
        if (fields == null) return 0;
        java.util.Set<String> present = new java.util.HashSet<>();
        for (FieldNode f : node.fields) present.add(f.name);
        for (MethodNode m : node.methods) if (m.name.startsWith("mcc$get$")) present.add(m.name.substring("mcc$get$".length()));
        int n = 0;
        for (var f : fields) {
            if (present.contains(f.name())) continue;
            String desc = shimDesc(f.desc(), classes);
            if (desc == null) continue;
            node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | (f.isStatic() ? Opcodes.ACC_STATIC : 0), f.name(), desc, null, null));
            present.add(f.name());
            if (desc.startsWith("[")) initEmptyArray(node, f.name(), desc, f.isStatic());
            n++;
        }
        return n;
    }

    /** Gives an array field an empty array (a plain field would be null: legacy code loops over vanilla's arrays). */
    private static void initEmptyArray(ClassNode node, String name, String desc, boolean isStatic) {
        org.objectweb.asm.tree.InsnList init = new org.objectweb.asm.tree.InsnList();
        if (!isStatic) init.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        init.add(new org.objectweb.asm.tree.InsnNode(Opcodes.ICONST_0));
        String element = desc.substring(1);
        switch (element.charAt(0)) {
            case 'Z' -> init.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_BOOLEAN));
            case 'B' -> init.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_BYTE));
            case 'C' -> init.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_CHAR));
            case 'S' -> init.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_SHORT));
            case 'I' -> init.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_INT));
            case 'J' -> init.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_LONG));
            case 'F' -> init.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_FLOAT));
            case 'D' -> init.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_DOUBLE));
            case 'L' -> init.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.ANEWARRAY, element.substring(1, element.length() - 1)));
            default -> init.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.ANEWARRAY, element));
        }
        init.add(new org.objectweb.asm.tree.FieldInsnNode(isStatic ? Opcodes.PUTSTATIC : Opcodes.PUTFIELD, node.name, name, desc));
        if (isStatic) {
            MethodNode clinit = null;
            for (MethodNode m : node.methods) if (m.name.equals("<clinit>")) clinit = m;
            if (clinit == null) {
                clinit = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
                clinit.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.RETURN));
                node.methods.add(clinit);
            }
            clinit.instructions.insert(init);
            clinit.maxStack = Math.max(clinit.maxStack, 3);
        } else {
            for (MethodNode m : node.methods) {
                if (!m.name.equals("<init>")) continue;
                m.instructions.insert(copy(init));
                m.maxStack = Math.max(m.maxStack, 3);
            }
        }
    }

    private static org.objectweb.asm.tree.InsnList copy(org.objectweb.asm.tree.InsnList list) {
        org.objectweb.asm.tree.InsnList out = new org.objectweb.asm.tree.InsnList();
        java.util.Map<org.objectweb.asm.tree.LabelNode, org.objectweb.asm.tree.LabelNode> labels = new java.util.HashMap<>();
        for (var insn : list) out.add(insn.clone(labels));
        return out;
    }

    /** The field descriptor with legacy types moved into the shim, or null when a type has no hand-written class. */
    private static String shimDesc(String desc, Path classes) {
        // Collections stay with the synthesized helpers: those default to empty values, a plain field to null.
        if (desc.startsWith("Ljava/util/") || desc.equals("Ljava/lang/Iterable;")
                || desc.startsWith("Lcom/google/common/collect/")) return null;
        int dims = 0;
        while (desc.charAt(dims) == '[') dims++;
        String elem = desc.substring(dims);
        if (!elem.startsWith("L")) return desc;
        String type = elem.substring(1, elem.length() - 1);
        if (type.startsWith("net/minecraft/") || type.startsWith("cpw/mods/fml/") || type.startsWith("net/minecraftforge/")) {
            if (!Files.exists(classes.resolve(PREFIX + type + ".class"))) return null;
            return desc.substring(0, dims) + "L" + PREFIX + type + ";";
        }
        return type.startsWith("java/") || type.startsWith("com/google/") || type.startsWith("org/apache/") ? desc : null;
    }

    private static final java.util.regex.Pattern UNNAMED_METHOD = java.util.regex.Pattern.compile("func_\\d+_[A-Za-z]+_?");

    /** MCP method names of 1.7.10 and 1.12.2 (vanilla's, private ones included); empty when the tables are not on the classpath. */
    private static java.util.Set<String> vanillaMethodNames;

    private static java.util.Set<String> vanillaMethodNames() {
        if (vanillaMethodNames == null) {
            java.util.Set<String> names = new java.util.HashSet<>();
            for (var v : new org.kylebeep.legacyconnector.loader.LegacyVersion[] {
                    org.kylebeep.legacyconnector.loader.LegacyVersion.V1_7_10, org.kylebeep.legacyconnector.loader.LegacyVersion.V1_12_2}) {
                try {
                    names.addAll(org.kylebeep.legacyconnector.loader.mapping.McpMappings.forVersion(v).methodNames());
                } catch (RuntimeException | LinkageError e) {
                    System.out.println("No MCP method names of " + v + ": " + e);
                }
            }
            vanillaMethodNames = names;
        }
        return vanillaMethodNames;
    }

    /**
     * Private methods of the shim's Minecraft classes that carry a vanilla method name become public. Mods opened vanilla's private
     * methods with access transformers (an AI mod's look helper calls {@code EntityLookHelper.updateRotation}, private in 1.12) and the
     * shim, written to match vanilla, keeps them private: the call failed with IllegalAccessError on every mob tick. The shim's own helpers
     * (no vanilla name) stay private. javac already calls private methods with invokevirtual, so a mod's override of an opened method
     * now takes part, as it did with FML's access transformers.
     *
     * <p>A method MCP never named stands in the shim under its raw id ({@code func_149807_p}), which only the original's own methods have: it opens
     * too. So does a private constructor made of the old game's types alone; one that takes a modern object is the shim's own.
     */
    static int openVanillaPrivates(ClassNode node) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0) return 0;
        if (!node.name.startsWith("legacyconnector/v1_7_10/net/minecraft/") && !node.name.startsWith("legacyconnector/v1_12_2/net/minecraft/")) return 0;
        java.util.Set<String> names = vanillaMethodNames();
        int n = 0;
        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_PRIVATE) == 0 || (m.access & (Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE)) != 0) continue;
            boolean open = m.name.equals("<init>") ? (node.access & Opcodes.ACC_ENUM) == 0 && !m.desc.contains("Lnet/minecraft/")
                    : names.contains(m.name) || UNNAMED_METHOD.matcher(m.name).matches();
            if (!open || m.name.startsWith("lambda$") || m.name.startsWith("mcc$")) continue;
            m.access = (m.access & ~Opcodes.ACC_PRIVATE) | Opcodes.ACC_PUBLIC;
            n++;
        }
        return n;
    }

    /**
     * A virtual shim field is read through a static {@code mcc$get$<name>(Owner)} (written through {@code mcc$set$<name>(Owner, value)}); a legacy
     * mixin's {@code @Accessor} of that field becomes an {@code @Invoker} of an instance {@code mcc$get$<name>()} (LegacyMixinConfigs.bridgeVirtualAccessors),
     * which hand-written shims had for a few fields only: the others read the empty phantom (null). Each static pair gets its instance twin here.
     */
    static int addInstanceFieldBridges(ClassNode node) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0) return 0;
        String self = "L" + node.name + ";";
        java.util.Set<String> have = new java.util.HashSet<>();
        for (var m : node.methods) have.add(m.name + m.desc);
        java.util.List<org.objectweb.asm.tree.MethodNode> added = new java.util.ArrayList<>();
        for (var m : node.methods) {
            if ((m.access & Opcodes.ACC_STATIC) == 0 || !(m.name.startsWith("mcc$get$") || m.name.startsWith("mcc$set$"))) continue;
            org.objectweb.asm.Type[] args = org.objectweb.asm.Type.getArgumentTypes(m.desc);
            org.objectweb.asm.Type ret = org.objectweb.asm.Type.getReturnType(m.desc);
            boolean getter = m.name.startsWith("mcc$get$");
            if (args.length != (getter ? 1 : 2) || !args[0].getDescriptor().equals(self)) continue;
            if (getter == (ret.getSort() == org.objectweb.asm.Type.VOID)) continue;
            String desc = getter ? "()" + ret.getDescriptor() : "(" + args[1].getDescriptor() + ")V";
            if (!have.add(m.name + desc)) continue;
            var b = new org.objectweb.asm.tree.MethodNode(Opcodes.ACC_PUBLIC, m.name, desc, null, null);
            b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
            if (!getter) b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(args[1].getOpcode(Opcodes.ILOAD), 1));
            b.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKESTATIC, node.name, m.name, m.desc, false));
            b.instructions.add(new org.objectweb.asm.tree.InsnNode(getter ? ret.getOpcode(Opcodes.IRETURN) : Opcodes.RETURN));
            b.maxStack = getter ? Math.max(1, ret.getSize()) : 1 + args[1].getSize();
            b.maxLocals = getter ? 1 : 1 + args[1].getSize();
            added.add(b);
        }
        node.methods.addAll(added);
        return added.size();
    }

    static boolean widen(ClassNode node) {
        boolean changed = EnumValuesField.open(node);
        int a = publicNonFinal(node.access, true);
        if (a != node.access) {
            node.access = a;
            changed = true;
        }
        for (MethodNode m : node.methods) {
            int w = publicNonFinal(m.access, (node.access & Opcodes.ACC_ENUM) == 0);
            if (w != m.access) {
                m.access = w;
                changed = true;
            }
        }
        for (FieldNode f : node.fields) {
            // Static fields too: mods replaced vanilla singletons (Blocks.quartz_ore = ...) through ATs. Constants
            // keep their ConstantValue attribute, so compiled-in values are unaffected.
            // Instance fields too: 1.7.10's were mostly non-final, and mod subclasses assign them in their constructors
            // (blockMaterial, blockHardness, ...), which the JVM rejects for a final field of another class.
            boolean isStatic = (node.access & Opcodes.ACC_INTERFACE) == 0 && (f.access & Opcodes.ACC_ENUM) == 0 && f.value == null;
            // Private fields too: legacy fields mods reached through access transformers (Block.unlocalizedName, ...).
            // Unlike methods, a widened field cannot change dispatch; subclasses can only shadow it.
            int fa = (f.access & Opcodes.ACC_SYNTHETIC) == 0 ? f.access & ~Opcodes.ACC_PRIVATE : f.access;
            int w = publicNonFinal(fa, isStatic);
            if (w != f.access) {
                f.access = w;
                changed = true;
            }
        }
        for (InnerClassNode ic : node.innerClasses) {
            if (!ic.name.startsWith("legacyconnector/")) continue;
            int w = publicNonFinal(ic.access, true);
            if (w != ic.access) {
                ic.access = w;
                changed = true;
            }
        }
        return changed;
    }

    private static int publicNonFinal(int access, boolean dropFinal) {
        if ((access & Opcodes.ACC_PRIVATE) != 0 || (access & Opcodes.ACC_SYNTHETIC) != 0) return access;
        access = (access & ~Opcodes.ACC_PROTECTED) | Opcodes.ACC_PUBLIC;
        if (dropFinal && (access & Opcodes.ACC_ENUM) == 0) access &= ~Opcodes.ACC_FINAL;
        return access;
    }
}
