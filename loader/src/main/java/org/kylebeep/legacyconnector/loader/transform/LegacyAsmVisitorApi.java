package org.kylebeep.legacyconnector.loader.transform;

import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.Label;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/** Lets legacy coremod visitors forward post-1.12 class features through the host ASM. */
final class LegacyAsmVisitorApi {
    private static final Set<String> VISITORS = Set.of("ClassVisitor", "FieldVisitor", "MethodVisitor",
            "AnnotationVisitor", "ModuleVisitor", "RecordComponentVisitor");
    private LegacyAsmVisitorApi() {}

    static byte[] upgrade(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        if (!upgrade(node)) return bytes;
        ClassWriter writer = MethodMaximums.writer(node);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Also upgrade visitors in translated mod jars, whose transformers may run again at runtime. */
    static boolean upgrade(ClassNode node) {
        boolean named = nameLevels(node);
        return upgradeVisitor(node) | named;
    }

    private static boolean upgradeVisitor(ClassNode node) {
        if (node.superName == null || !node.superName.startsWith("org/objectweb/asm/")
                || !VISITORS.contains(node.superName.substring("org/objectweb/asm/".length()))) return false;
        boolean changed = false, fromAsm4 = false;
        for (var method : node.methods) {
            if (!method.name.equals("<init>")) continue;
            for (AbstractInsnNode n = method.instructions.getFirst(); n != null; n = n.getNext()) {
                if (!(n instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESPECIAL
                        || !call.owner.equals(node.superName) || !call.name.equals("<init>")
                        || !(call.desc.equals("(I)V") || call.desc.equals("(IL" + node.superName + ";)V"))) continue;
                AbstractInsnNode arg = previous(call);
                if (!call.desc.equals("(I)V")) {
                    if (!(arg instanceof VarInsnNode v) || v.getOpcode() != Opcodes.ALOAD) continue;
                    arg = previous(arg);
                }
                AbstractInsnNode receiver = previous(arg);
                if (!(receiver instanceof VarInsnNode v) || v.getOpcode() != Opcodes.ALOAD || v.var != 0) continue;
                if (arg instanceof LdcInsnNode literal && literal.cst instanceof Integer api
                        && api >= Opcodes.ASM4 && api < Opcodes.ASM9 && (api & 0xffff) == 0) {
                    if (api < Opcodes.ASM5) fromAsm4 = true;
                    literal.cst = Opcodes.ASM9;
                    changed = true;
                } else if (arg instanceof VarInsnNode level && level.getOpcode() == Opcodes.ILOAD
                        && !(level.getNext() instanceof LdcInsnNode raised && Integer.valueOf(Opcodes.ASM9).equals(raised.cst))) {
                    // an anonymous visitor (new ClassVisitor(ASM5, cv) { ... }) gets the level as a constructor argument: at least ASM9
                    method.instructions.insert(level, new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Math", "max", "(II)I", false));
                    method.instructions.insert(level, new LdcInsnNode(Opcodes.ASM9));
                    method.maxStack++; // the ASM9 operand sits on the stack beside the argument
                    changed = true;
                }
            }
        }
        if (fromAsm4 && node.superName.equals(METHOD_VISITOR)) bridgeOldMethodInsn(node);
        return changed;
    }

    private static final String ASM = "org/objectweb/asm/";
    private static final String CV = "Lorg/objectweb/asm/ClassVisitor;", MV = "Lorg/objectweb/asm/MethodVisitor;", S = "Ljava/lang/String;",
            REMAPPER = "Lorg/objectweb/asm/commons/Remapper;";

    /**
     * The constructors of ASM 4 whose first number is the API level (read from asm-all 4.0). The same classes have constructors that begin with an
     * access flag or an opcode ({@code new MethodNode(access, name, ...)}), so the whole descriptor counts.
     */
    private static final Set<String> TAKES_LEVEL = Set.of(
            "AnnotationVisitor(I)V", "AnnotationVisitor(ILorg/objectweb/asm/AnnotationVisitor;)V", "ClassVisitor(I)V", "ClassVisitor(I" + CV + ")V",
            "FieldVisitor(I)V", "FieldVisitor(ILorg/objectweb/asm/FieldVisitor;)V", "MethodVisitor(I)V", "MethodVisitor(I" + MV + ")V",
            "commons/AdviceAdapter(I" + MV + "I" + S + S + ")V", "commons/AnalyzerAdapter(I" + S + "I" + S + S + MV + ")V",
            "commons/CodeSizeEvaluator(I" + MV + ")V", "commons/GeneratorAdapter(I" + MV + "I" + S + S + ")V", "commons/InstructionAdapter(I" + MV + ")V",
            "commons/JSRInlinerAdapter(I" + MV + "I" + S + S + S + "[" + S + ")V", "commons/LocalVariablesSorter(II" + S + MV + ")V",
            "commons/RemappingAnnotationAdapter(ILorg/objectweb/asm/AnnotationVisitor;" + REMAPPER + ")V", "commons/RemappingClassAdapter(I" + CV + REMAPPER + ")V",
            "commons/RemappingFieldAdapter(ILorg/objectweb/asm/FieldVisitor;" + REMAPPER + ")V", "commons/RemappingMethodAdapter(II" + S + MV + REMAPPER + ")V",
            "commons/RemappingSignatureAdapter(ILorg/objectweb/asm/signature/SignatureVisitor;" + REMAPPER + ")V", "commons/SerialVersionUIDAdder(I" + CV + ")V",
            "commons/StaticInitMerger(I" + S + CV + ")V", "commons/TryCatchBlockSorter(I" + MV + "I" + S + S + S + "[" + S + ")V", "signature/SignatureVisitor(I)V",
            "tree/AnnotationNode(I" + S + ")V", "tree/ClassNode(I)V", "tree/FieldNode(II" + S + S + S + "Ljava/lang/Object;)V", "tree/MethodNode(I)V",
            "tree/MethodNode(II" + S + S + S + "[" + S + ")V", "tree/analysis/BasicInterpreter(I)V", "tree/analysis/BasicVerifier(I)V",
            "tree/analysis/Interpreter(I)V", "tree/analysis/SourceInterpreter(I)V", "util/ASMifier(I" + S + "I)V", "util/CheckClassAdapter(I" + CV + "Z)V",
            "util/CheckFieldAdapter(ILorg/objectweb/asm/FieldVisitor;)V", "util/CheckMethodAdapter(I" + MV + "Ljava/util/Map;)V",
            "util/CheckSignatureAdapter(IILorg/objectweb/asm/signature/SignatureVisitor;)V", "util/Printer(I)V", "util/Textifier(I)V");

    /**
     * ASM 4.0 kept whatever number a visitor or node was given as its API level and never looked at it: {@code new MethodNode(4, access, name, ...)}, the
     * plain version, worked as {@code Opcodes.ASM4} (4 &lt;&lt; 16) did. Later versions of ASM refuse it ("Unsupported api 4"), which ended the whole
     * transformer, and the methods it gives a game class were missing. A number below ASM4 becomes ASM4, the only level there was.
     */
    private static boolean nameLevels(ClassNode node) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            java.util.List<MethodInsnNode> calls = new java.util.ArrayList<>();
            for (AbstractInsnNode n : method.instructions) {
                if (n instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>") && call.owner.startsWith(ASM)
                        && TAKES_LEVEL.contains(call.owner.substring(ASM.length()) + call.desc)) calls.add(call);
            }
            if (calls.isEmpty()) continue;
            Frame<SourceValue>[] frames;
            try {
                frames = new Analyzer<>(new SourceInterpreter()).analyze(node.name, method);
            } catch (AnalyzerException | RuntimeException e) {
                continue;
            }
            Set<AbstractInsnNode> levels = new java.util.LinkedHashSet<>();
            for (MethodInsnNode call : calls) {
                Frame<SourceValue> frame = frames[method.instructions.indexOf(call)];
                if (frame != null) levels.addAll(frame.getStack(frame.getStackSize() - Type.getArgumentTypes(call.desc).length).insns);
            }
            for (AbstractInsnNode level : levels) {
                int number = number(level);
                if (number < 0 || number >= Opcodes.ASM4) continue;
                method.instructions.set(level, new LdcInsnNode(Opcodes.ASM4));
                changed = true;
            }
        }
        return changed;
    }

    /** The number an instruction pushes, -1 for none or a negative one. */
    private static int number(AbstractInsnNode n) {
        int op = n.getOpcode();
        if (op >= Opcodes.ICONST_0 && op <= Opcodes.ICONST_5) return op - Opcodes.ICONST_0;
        if (n instanceof IntInsnNode push && op != Opcodes.NEWARRAY) return push.operand;
        return n instanceof LdcInsnNode literal && literal.cst instanceof Integer i ? i : -1;
    }

    private static final String METHOD_VISITOR = "org/objectweb/asm/MethodVisitor";
    private static final String OLD_CALL = "(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;)V";
    private static final String NEW_CALL = "(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Z)V";
    private static final String SUPER_CALL = "mcc$superMethodInsn";

    /**
     * An ASM4 method visitor that overrides the 4-argument {@code visitMethodInsn}: from ASM5 on, ASM calls the 5-argument form, which no longer
     * falls back to the 4-argument one, so the raised visitor would never see a method call (Player API's constructor visitor inserts its
     * per-player object after the super constructor call there). The visitor gets a 5-argument override that calls its 4-argument one (a call
     * the old API cannot express, an interface flag that does not follow from the opcode, goes on unchanged), and its own {@code super} calls of
     * the 4-argument form go to the 5-argument super method (the 4-argument super method would call the new override again).
     */
    private static void bridgeOldMethodInsn(ClassNode node) {
        boolean old = false;
        for (MethodNode m : node.methods) {
            if (m.name.equals("visitMethodInsn") && m.desc.equals(NEW_CALL)) return;
            if (m.name.equals("visitMethodInsn") && m.desc.equals(OLD_CALL) && (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) == 0) old = true;
        }
        if (!old) return;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode n : m.instructions) {
                if (n instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(METHOD_VISITOR)
                        && call.name.equals("visitMethodInsn") && call.desc.equals(OLD_CALL)) {
                    call.owner = node.name;
                    call.name = SUPER_CALL;
                }
            }
        }
        // the super method with the flag the old API implied
        MethodNode sup = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC, SUPER_CALL, OLD_CALL, null, null);
        sup.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int i = 1; i <= 4; i++) sup.instructions.add(new VarInsnNode(i == 1 ? Opcodes.ILOAD : Opcodes.ALOAD, i));
        interfaceFlag(sup);
        sup.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, METHOD_VISITOR, "visitMethodInsn", NEW_CALL, false));
        sup.instructions.add(new InsnNode(Opcodes.RETURN));
        sup.maxStack = 8;
        sup.maxLocals = 5;
        node.methods.add(sup);
        // the new override
        MethodNode bridge = new MethodNode(Opcodes.ACC_PUBLIC, "visitMethodInsn", NEW_CALL, null, null);
        LabelNode passOn = new LabelNode(new Label());
        bridge.instructions.add(new VarInsnNode(Opcodes.ILOAD, 5));
        interfaceFlag(bridge);
        bridge.instructions.add(new JumpInsnNode(Opcodes.IF_ICMPNE, passOn));
        bridge.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int i = 1; i <= 4; i++) bridge.instructions.add(new VarInsnNode(i == 1 ? Opcodes.ILOAD : Opcodes.ALOAD, i));
        bridge.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "visitMethodInsn", OLD_CALL, false));
        bridge.instructions.add(new InsnNode(Opcodes.RETURN));
        bridge.instructions.add(passOn);
        if ((node.version & 0xFFFF) >= Opcodes.V1_6) bridge.instructions.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        bridge.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int i = 1; i <= 5; i++) bridge.instructions.add(new VarInsnNode(i == 1 || i == 5 ? Opcodes.ILOAD : Opcodes.ALOAD, i));
        bridge.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, METHOD_VISITOR, "visitMethodInsn", NEW_CALL, false));
        bridge.instructions.add(new InsnNode(Opcodes.RETURN));
        bridge.maxStack = 8;
        bridge.maxLocals = 6;
        node.methods.add(bridge);
    }

    /** Pushes {@code opcode == INVOKEINTERFACE} for the opcode in local 1, without a branch (no stack map frame): 1 - ((x | -x) >>> 31), x = opcode - 185. */
    private static void interfaceFlag(MethodNode m) {
        m.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
        m.instructions.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.SIPUSH, Opcodes.INVOKEINTERFACE));
        m.instructions.add(new InsnNode(Opcodes.ISUB));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        m.instructions.add(new InsnNode(Opcodes.INEG));
        m.instructions.add(new InsnNode(Opcodes.IOR));
        m.instructions.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, 31));
        m.instructions.add(new InsnNode(Opcodes.IUSHR));
        m.instructions.add(new InsnNode(Opcodes.ICONST_1));
        m.instructions.add(new InsnNode(Opcodes.SWAP));
        m.instructions.add(new InsnNode(Opcodes.ISUB));
    }

    private static AbstractInsnNode previous(AbstractInsnNode node) {
        do { node = node.getPrevious(); } while (node != null && node.getOpcode() < 0);
        return node;
    }
}
