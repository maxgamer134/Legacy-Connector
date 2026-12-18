package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import java.util.function.IntSupplier;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A stage-D trampoline for a method reference to a protected method inherited from another package ({@code this::addButton} in a {@code Screen}
 * subclass; cc-tweaked's {@code ComputerScreenBase}): the trampoline takes the receiver as the calling class, so the JVM's verifier accepts the protected
 * call. The classes are defined by a class loader of their own, which the JVM verifies (classes of the application loader may skip it).
 */
class TrampolineProtectedAccessTest {
    private static final Handle METAFACTORY = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
                    + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);

    /** {@code p1.Base}: a public class with {@code protected int prot()} answering 7. */
    private static ClassNode base() {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "p1/Base";
        n.superName = "java/lang/Object";
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(init);
        MethodNode prot = new MethodNode(Opcodes.ACC_PROTECTED, "prot", "()I", null, null);
        prot.instructions.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, 7));
        prot.instructions.add(new InsnNode(Opcodes.IRETURN));
        n.methods.add(prot);
        return n;
    }

    /** {@code p2.Sub extends p1.Base}: {@code public IntSupplier sup() { return this::prot; }}. */
    private static ClassNode sub(InvokeDynamicInsnNode[] indyOut) {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "p2/Sub";
        n.superName = "p1/Base";
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "p1/Base", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(init);
        MethodNode sup = new MethodNode(Opcodes.ACC_PUBLIC, "sup", "()Ljava/util/function/IntSupplier;", null, null);
        InvokeDynamicInsnNode indy = new InvokeDynamicInsnNode("getAsInt", "(Lp2/Sub;)Ljava/util/function/IntSupplier;", METAFACTORY,
                Type.getType("()I"), new Handle(Opcodes.H_INVOKEVIRTUAL, "p1/Base", "prot", "()I", false), Type.getType("()I"));
        sup.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        sup.instructions.add(indy);
        sup.instructions.add(new InsnNode(Opcodes.ARETURN));
        n.methods.add(sup);
        indyOut[0] = indy;
        return n;
    }

    /** Routes the reference of {@code Sub.sup} through a trampoline, with the receiver type the builder picks or the handle's owner. */
    private static IntSupplier run(boolean pickReceiver) throws Exception {
        ClassNode base = base();
        InvokeDynamicInsnNode[] indy = new InvokeDynamicInsnNode[1];
        ClassNode sub = sub(indy);
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(base).add(sub);
        Handle hd = (Handle) indy[0].bsmArgs[1];
        String receiver = pickReceiver ? Mc1201Migration.trampolineReceiver(indy[0], 1, hd, hd.getTag(), sub, h) : null;
        if (pickReceiver) assertEquals("p2/Sub", receiver, "the trampoline takes the calling class");
        Mc1201Migration.Counts c = new Mc1201Migration.Counts();
        c.current = sub;
        indy[0].bsmArgs[1] = Mc1201Migration.trampoline(c, hd, hd.getTag(), receiver);
        sub.methods.addAll(c.trampolines);
        Map<String, byte[]> bytes = Map.of("p1.Base", write(base), "p2.Sub", write(sub));
        ClassLoader loader = new ClassLoader(TrampolineProtectedAccessTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] b = bytes.get(name);
                if (b == null) throw new ClassNotFoundException(name);
                return defineClass(name, b, 0, b.length);
            }
        };
        Class<?> cls = Class.forName("p2.Sub", true, loader);
        Object o = cls.getConstructor().newInstance();
        return (IntSupplier) cls.getMethod("sup").invoke(o);
    }

    private static byte[] write(ClassNode n) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES) {
            @Override
            protected String getCommonSuperClass(String a, String b) {
                return "java/lang/Object";
            }
        };
        n.accept(w);
        return w.toByteArray();
    }

    @Test
    void aTrampolineOfAnInheritedProtectedMethodTakesTheCallingClassAndVerifies() throws Exception {
        assertEquals(7, run(true).getAsInt());
    }

    @Test
    void theOwnersTypeAsReceiverIsWhatTheVerifierRefused() {
        // the shape of the trampoline before the fix: "Bad access to protected data in invokevirtual"
        assertThrows(VerifyError.class, () -> run(false));
    }
}
