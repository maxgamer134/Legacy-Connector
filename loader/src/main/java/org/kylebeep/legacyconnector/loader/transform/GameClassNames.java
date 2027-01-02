package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.kylebeep.legacyconnector.loader.synth.LegacyHierarchyData;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * A 1.7.10 or 1.12.2 mod that asks a class of the game for its name is told the name that version gave it ({@code net.minecraft.entity.Entity}), not the one
 * it has in the shim. Mods walk up a class's parents until the name starts with {@code net.minecraft.}, switch on the name, cut the package off, look it up in
 * a config or save it. The questions ({@code Class.getName} and its like, also as method handles) go to {@code LegacyClassNames} of the runtime, and the
 * names of game classes the mod holds as constants, which {@link LegacyRemapper#mapString} relocated, are the original ones again, so both sides of a
 * comparison agree. Looking a class up by such a name works through {@code ReflectionCompat}; a constant given straight to a lookup stays relocated.
 *
 * <p>Left alone, because they need the class's real name: classes that write or read byte code (ASM, Javassist, coremods), methods that make a path or an
 * internal name of it ({@code replace('.', '/')}), slashed names and descriptors, and the libraries of {@link #CLASS_FILE_LIBRARIES}. A question about one of the mod's own classes that the code shows to be one
 * ({@code Own.class.getName()}, {@code this.getClass().getName()}) is not touched and costs nothing.</p>
 */
public final class GameClassNames {
    private static final String RUNTIME = "org/kylebeep/legacyconnector/compat/jdk/";
    private static final String NAMES = RUNTIME + "LegacyClassNames";
    private static final String STRING = "()Ljava/lang/String;";
    private static final Set<String> QUESTIONS = Set.of("getName", "getSimpleName", "getCanonicalName", "getTypeName", "toString");
    private static final String LOAD_CLASS = "(Ljava/lang/String;)Ljava/lang/Class;";

    /** kotlin-reflect; what of it a mod sees is outside {@link #KOTLIN_COMPILER}. */
    private static final String KOTLIN_REFLECT = "kotlin/reflect/jvm/internal/", KOTLIN_COMPILER = KOTLIN_REFLECT + "impl/";

    /**
     * Libraries, in any package they were moved to, that compare {@code Class.getName} with names they read from class files, annotations or signatures, or
     * write it into classes they make. Those names are the relocated ones ({@link KotlinMetadataRelocator}, {@link ScalaSigRelocator}), so all classes of such
     * a library need the real ones, also the many that touch no byte code themselves. kotlin-reflect told {@code net.minecraft.util.ITickable} for the class its
     * metadata calls {@code legacyconnector.v1_12_2.net.minecraft.util.ITickable} finds no such parent: "Incomplete hierarchy for class ...".
     */
    private static final String[] CLASS_FILE_LIBRARIES = {KOTLIN_REFLECT, "scala/reflect/", "scala/tools/", "io/github/classgraph/", "net/bytebuddy/", "javassist/",
            "org/codehaus/groovy/", "org/apache/groovy/", "groovy/lang/", "org/mozilla/javascript/"};

    private final LegacyVersion version;
    private final ShimIndex shim;
    private final String[] prefixes;
    /** In a mixin {@code this} is an object of the game. */
    private boolean mixin;

    private GameClassNames(LegacyVersion version, ShimIndex shim) {
        this.version = version;
        this.shim = shim;
        this.prefixes = new String[] {version.linkPrefix().replace('/', '.'), version.synthPrefix().replace('/', '.')};
    }

    /** The versions whose own names the shim's classes have; the older ones hosted on the 1.7.10 shim had others. */
    public static boolean handles(LegacyVersion version) {
        return version == LegacyVersion.V1_7_10 || version == LegacyVersion.V1_12_2;
    }

    /** @return the questions and constants changed; run after every pass that reads the relocated names */
    public static int apply(ClassNode node, LegacyVersion version, ShimIndex shim) {
        if (!handles(version)) return 0;
        if (ofClassFileLibrary(node.name)) return isIn(node.name, KOTLIN_REFLECT) && !isIn(node.name, KOTLIN_COMPILER) ? tellOriginals(node) : 0;
        if (!concerned(node) || JavaCompatRedirects.runsOutsideTheGame(node.name) || needsRealNames(node)) return 0;
        return new GameClassNames(version, shim).apply(node);
    }

    private static boolean ofClassFileLibrary(String name) {
        for (String library : CLASS_FILE_LIBRARIES) if (isIn(name, library)) return true;
        return false;
    }

    /** Whether a class is in the package, or in a copy of it below another one ({@code example/shadow/kotlin/reflect/...}). */
    private static boolean isIn(String name, String folder) {
        for (int at = name.indexOf(folder); at >= 0; at = name.indexOf(folder, at + 1)) if (at == 0 || name.charAt(at - 1) == '/') return true;
        return false;
    }

    /** {@code KClass.qualifiedName} and the texts of Kotlin's classes, types and members go to the mod: with the old names, like {@code Class.getName}. */
    private static int tellOriginals(ClassNode node) {
        int count = 0;
        for (MethodNode method : node.methods) {
            if (!method.desc.equals(STRING) || !method.name.equals("getQualifiedName") && !method.name.equals("toString")) continue;
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() != Opcodes.ARETURN) continue;
                method.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, NAMES, "withoutRoots", "(Ljava/lang/String;)Ljava/lang/String;", false));
                count++;
            }
        }
        return count;
    }

    /** The one walk that every class pays for: whether there is a question or a relocated constant in it at all. */
    private static boolean concerned(ClassNode node) {
        for (FieldNode field : node.fields) if (field.value instanceof String s && s.contains("legacyconnector")) return true;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof LdcInsnNode ldc ? ldc.cst instanceof String s && s.contains("legacyconnector")
                        : insn instanceof MethodInsnNode call ? asks(call.owner, call.name, call.desc) || loadsClass(call)
                        : insn instanceof InvokeDynamicInsnNode indy && hasQuestion(indy)) return true;
            }
        }
        return false;
    }

    private int apply(ClassNode node) {
        mixin = node.invisibleAnnotations != null && node.invisibleAnnotations.stream().anyMatch(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;"));
        int count = 0;
        for (FieldNode field : node.fields) {
            if (!(field.value instanceof String s)) continue;
            String original = original(s);
            if (original == null) continue;
            field.value = original;
            count++;
        }
        for (MethodNode method : node.methods) count += apply(node, method);
        return count;
    }

    private int apply(ClassNode node, MethodNode method) {
        List<LdcInsnNode> constants = null;
        List<AbstractInsnNode> questions = null;
        boolean lookups = false;
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof LdcInsnNode ldc) {
                if (ldc.cst instanceof String s && original(s) != null) (constants == null ? constants = new ArrayList<>() : constants).add(ldc);
                else if (".".equals(ldc.cst) || "\\.".equals(ldc.cst)) {
                    if (next(ldc) instanceof LdcInsnNode to && "/".equals(to.cst)) return 0;
                }
            } else if (insn instanceof IntInsnNode dot && dot.operand == '.') {
                if (next(dot) instanceof IntInsnNode slash && slash.operand == '/') return 0;
            } else if (insn instanceof MethodInsnNode call) {
                if (call.getOpcode() == Opcodes.INVOKEVIRTUAL && (asks(call.owner, call.name, call.desc) && !ofOwnClass(method, call) || loadsClass(call))) {
                    (questions == null ? questions = new ArrayList<>() : questions).add(call);
                }
                lookups |= isLookup(call);
            } else if (insn instanceof InvokeDynamicInsnNode indy && hasQuestion(indy)) {
                (questions == null ? questions = new ArrayList<>() : questions).add(indy);
            }
        }
        if (constants == null && questions == null) return 0;
        int count = 0;
        if (constants != null) {
            Set<AbstractInsnNode> kept = lookups ? lookedUp(node, method) : Set.of();
            if (kept == null) return 0; // code the analysis does not follow: all of the method stays as it is, so its two sides still agree
            for (LdcInsnNode ldc : constants) {
                if (kept.contains(ldc)) continue;
                ldc.cst = original((String) ldc.cst);
                count++;
            }
        }
        if (questions != null) {
            for (AbstractInsnNode asked : questions) {
                if (asked instanceof InvokeDynamicInsnNode indy) {
                    for (int i = 0; i < indy.bsmArgs.length; i++) {
                        if (indy.bsmArgs[i] instanceof Handle h && isQuestion(h)) indy.bsmArgs[i] =
                                new Handle(Opcodes.H_INVOKESTATIC, NAMES, h.getName(), "(L" + h.getOwner() + ";)Ljava/lang/String;", false);
                    }
                } else {
                    MethodInsnNode call = (MethodInsnNode) asked;
                    boolean load = loadsClass(call);
                    method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, load ? RUNTIME + "ReflectionCompat" : NAMES, call.name,
                            load ? "(Ljava/lang/ClassLoader;Ljava/lang/String;)Ljava/lang/Class;" : "(L" + call.owner + ";)Ljava/lang/String;", false));
                }
                count++;
            }
        }
        return count;
    }

    private static boolean asks(String owner, String name, String desc) {
        if (!desc.equals(STRING)) return false;
        return switch (owner) {
            case "java/lang/Class" -> QUESTIONS.contains(name);
            case "java/lang/Package" -> name.equals("getName");
            case "java/lang/StackTraceElement" -> name.equals("getClassName");
            default -> false;
        };
    }

    private static boolean isQuestion(Handle h) {
        return h.getTag() == Opcodes.H_INVOKEVIRTUAL && asks(h.getOwner(), h.getName(), h.getDesc());
    }

    private static boolean hasQuestion(InvokeDynamicInsnNode indy) {
        for (Object arg : indy.bsmArgs) if (arg instanceof Handle h && isQuestion(h)) return true;
        return false;
    }

    private static boolean loadsClass(MethodInsnNode call) {
        return call.getOpcode() == Opcodes.INVOKEVIRTUAL && call.name.equals("loadClass") && call.desc.equals(LOAD_CLASS)
                && (call.owner.equals("java/lang/ClassLoader") || call.owner.equals("java/net/URLClassLoader") || call.owner.equals("java/security/SecureClassLoader")
                        || call.owner.endsWith("/net/minecraft/launchwrapper/LaunchClassLoader"));
    }

    /** {@code Own.class.getName()} and {@code this.getClass().getName()} in a mod's class: a parent of the game cannot be what is asked. */
    private boolean ofOwnClass(MethodNode method, MethodInsnNode call) {
        AbstractInsnNode asked = previous(call);
        if (asked instanceof LdcInsnNode ldc && ldc.cst instanceof Type t) return !t.getInternalName().contains("legacyconnector");
        return !mixin && asked instanceof MethodInsnNode get && get.name.equals("getClass") && get.desc.equals("()Ljava/lang/Class;")
                && (method.access & Opcodes.ACC_STATIC) == 0 && previous(get) instanceof VarInsnNode self && self.getOpcode() == Opcodes.ALOAD && self.var == 0;
    }

    /** Calls that find a class or package by the name they are given; the layer's own helpers count, as they were given relocated names by other passes. */
    private static boolean isLookup(MethodInsnNode call) {
        if (!call.desc.contains("Ljava/lang/String;")) return false;
        return call.owner.startsWith("org/kylebeep/legacyconnector/") || call.name.equals("loadClass") || call.name.equals("findClass") || call.name.equals("getClassBytes")
                || call.owner.equals("java/lang/Class") && call.name.equals("forName") || call.owner.equals("java/lang/Package") || call.owner.equals("com/google/common/reflect/ClassPath")
                || isIn(call.owner, "io/github/classgraph/");
    }

    /** The constants that go straight into a lookup; null when the method cannot be followed. */
    private static Set<AbstractInsnNode> lookedUp(ClassNode node, MethodNode method) {
        Set<AbstractInsnNode> out = Collections.newSetFromMap(new IdentityHashMap<>());
        int maxStack = method.maxStack;
        try {
            method.maxStack = maxStack + 8; // earlier passes insert calls
            Frame<SourceValue>[] frames = new Analyzer<>(new SourceInterpreter()).analyze(node.name, method);
            for (int i = 0; i < frames.length; i++) {
                if (frames[i] == null || !(method.instructions.get(i) instanceof MethodInsnNode call) || !isLookup(call)) continue;
                int args = Type.getArgumentTypes(call.desc).length;
                for (int k = 0; k < args; k++) out.addAll(frames[i].getStack(frames[i].getStackSize() - 1 - k).insns);
            }
            return out;
        } catch (AnalyzerException | RuntimeException e) {
            return null;
        } finally {
            method.maxStack = maxStack;
        }
    }

    /** Whether the class handles byte code, whose names must be the real ones: it uses a byte code library, defines classes or is a coremod's. */
    private static boolean needsRealNames(ClassNode node) {
        if (byteCode(node.superName)) return true;
        for (String i : node.interfaces) {
            if (byteCode(i) || i.endsWith("/IClassTransformer") || i.endsWith("/IFMLLoadingPlugin")) return true;
        }
        for (FieldNode f : node.fields) if (byteCode(f.desc)) return true;
        for (MethodNode m : node.methods) {
            if (byteCode(m.desc)) return true;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode call && (byteCode(call.owner) || call.name.equals("defineClass"))
                        || insn instanceof TypeInsnNode type && byteCode(type.desc)) return true;
            }
        }
        return false;
    }

    /** A name or descriptor with a type of a byte code library in it. */
    private static boolean byteCode(String name) {
        return name != null && (name.contains("/objectweb/asm/") || name.contains("javassist/") || name.contains("/spongepowered/asm/lib/")
                || name.contains("/spongepowered/asm/mixin/transformer/") || shadedAsm(name));
    }

    /** The classes every copy of ASM has, whatever package a library moved it to. */
    private static final String[] ASM_CLASSES = {"Type", "ClassVisitor", "ClassWriter", "ClassReader", "ClassAdapter", "MethodVisitor", "FieldVisitor"};

    /**
     * ASM inside another library ({@code net/sf/cglib/asm/Type}, {@code org/mvel2/asm/ClassWriter}): CGLIB writes the classes it makes with the names its
     * own {@code Type} asks for, and a class made with the old game's names finds none of them.
     */
    private static boolean shadedAsm(String name) {
        for (int at = name.indexOf("/asm/"); at >= 0; at = name.indexOf("/asm/", at + 1)) {
            for (String type : ASM_CLASSES) {
                int end = at + 5 + type.length();
                if (name.startsWith(type, at + 5) && (end == name.length() || !Character.isJavaIdentifierPart(name.charAt(end)))) return true;
            }
        }
        return false;
    }

    /** What the constant was before {@link LegacyRemapper#mapString}, or null when it does not name a class or package this version of the game had. */
    private String original(String s) {
        int at = 0;
        if (s.startsWith("class ")) at = 6;
        else if (s.startsWith("interface ")) at = 10;
        while (at < s.length() && s.charAt(at) == '[') at++;
        if (at > 0 && s.charAt(at - 1) == '[' && at < s.length() && s.charAt(at) == 'L') at++;
        if (!s.startsWith("legacyconnector", at)) return null;
        for (String prefix : prefixes) {
            if (!s.startsWith(prefix, at)) continue;
            String name = s.substring(at + prefix.length());
            if (!name.startsWith("net.minecraft") && !name.startsWith("cpw.mods.fml")) return null;
            return known(name.endsWith(";") ? name.substring(0, name.length() - 1) : name) ? s.substring(0, at) + name : null;
        }
        return null;
    }

    /**
     * A name that version did not have (a mod asking whether it runs in a newer game: {@code net.minecraft.world.entity.Entity}) stays relocated: under its
     * own name a lookup through a helper method would find the class of the game that runs now.
     */
    private boolean known(String dotted) {
        String name = dotted.replace('.', '/');
        LegacyHierarchyData data = LegacyHierarchyData.forVersion(version);
        return data.get(name) != null || shim != null && shim.contains(version.linkPrefix() + name) || data.hasNameStartingWith(name);
    }

    private static AbstractInsnNode next(AbstractInsnNode insn) {
        do insn = insn.getNext(); while (insn != null && insn.getOpcode() < 0);
        return insn;
    }

    private static AbstractInsnNode previous(AbstractInsnNode insn) {
        do insn = insn.getPrevious(); while (insn != null && insn.getOpcode() < 0);
        return insn;
    }
}
