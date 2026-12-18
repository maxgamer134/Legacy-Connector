package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The kept-code check finds what runs 45 to 47 found only at model load. */
class KeptCheck1201Test implements Opcodes {
    private static final String EFH = "net/neoforged/neoforge/common/data/ExistingFileHelper";

    private static ClassNode cls(String name, String superName) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = superName;
        return n;
    }

    private static byte[] bytes(ClassNode n) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        n.accept(w);
        return w.toByteArray();
    }

    /** Run 47: the kept provider hands a helper whose shell lost its super class to a constructor taking ExistingFileHelper. */
    @Test
    void aShellPassedWhereItsFormerSuperClassIsExpectedDoesNotVerify() {
        ClassNode helper = cls("gt/data/RuntimeExistingFileHelper", "java/lang/Object"); // the shell as written
        helper.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC | ACC_FINAL, "INSTANCE", "Lgt/data/RuntimeExistingFileHelper;", null, null));
        ClassNode kept = cls("gt/data/RuntimeBlockStateProvider", "java/lang/Object");
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new FieldInsnNode(GETSTATIC, helper.name, "INSTANCE", "Lgt/data/RuntimeExistingFileHelper;"));
        init.instructions.add(new MethodInsnNode(INVOKESTATIC, "gt/data/Use", "take", "(L" + EFH + ";)V", false));
        init.instructions.add(new InsnNode(RETURN));
        kept.methods.add(init);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(helper);
        h.add(kept);

        List<String> findings = KeptCheck1201.check(Map.of(kept.name, bytes(kept)), Set.of(kept.name), Map.of(helper.name, helper), Set.of(), s -> false, h);

        assertTrue(findings.stream().anyMatch(f -> f.contains("RuntimeBlockStateProvider.<init>()V does not verify")), findings.toString());
    }

    @Test
    void callsOfADroppedShellMethodAndOfAnEmptiedMethodAreListed() {
        ClassNode shell = cls("m/data/GenShell", "java/lang/Object");
        ClassNode kept = cls("m/data/Kept", "java/lang/Object");
        MethodNode run = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(Lm/data/GenShell;)V", null, null);
        run.instructions.add(new VarInsnNode(ALOAD, 0));
        run.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, shell.name, "generate", "()V", false));
        run.instructions.add(new MethodInsnNode(INVOKESTATIC, "m/Util", "lang", "()V", false));
        run.instructions.add(new MethodInsnNode(INVOKESTATIC, "m/Util", "fine", "()V", false));
        run.instructions.add(new InsnNode(RETURN));
        kept.methods.add(run);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(shell);
        h.add(kept);

        List<String> findings = KeptCheck1201.check(Map.of(kept.name, bytes(kept)), Set.of(kept.name), Map.of(shell.name, shell), Set.of("m/Util.lang()V"), s -> false, h);

        assertTrue(findings.stream().anyMatch(f -> f.contains("m.data.GenShell.generate()V of a shell")), findings.toString());
        assertTrue(findings.stream().anyMatch(f -> f.contains("m.Util.lang()V, emptied")), findings.toString());
        assertTrue(findings.stream().noneMatch(f -> f.contains("fine")), findings.toString());
    }

    @Test
    void codeThatLinksAndVerifiesHasNoFindings() {
        ClassNode kept = cls("m/data/Kept", "java/lang/Object");
        MethodNode run = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(Ljava/util/ArrayList;)Ljava/util/List;", null, null);
        run.instructions.add(new VarInsnNode(ALOAD, 0));
        run.instructions.add(new InsnNode(ARETURN));
        kept.methods.add(run);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(kept);

        List<String> findings = KeptCheck1201.check(Map.of(kept.name, bytes(kept)), Set.of(kept.name), Map.of(), Set.of(), s -> false, h);

        assertTrue(findings.isEmpty(), findings.toString());
    }

    /** Run 48: Registrate's ProviderType lambda returns a shell that lost the interface the lambda's type returns. */
    @Test
    void aLambdaReturningAShellAsAnInterfaceItLostIsListed() {
        ClassNode iface = cls("reg/RegistrateProvider", "java/lang/Object");
        iface.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        ClassNode shell = cls("reg/RegistrateItemModelProvider", "java/lang/Object"); // the shell, without the interface
        ClassNode type = cls("reg/ProviderType", "java/lang/Object");
        MethodNode clinit = new MethodNode(ACC_STATIC, "<clinit>", "()V", null, null);
        org.objectweb.asm.Handle bsm = new org.objectweb.asm.Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        clinit.instructions.add(new org.objectweb.asm.tree.InvokeDynamicInsnNode("get", "()Ljava/util/function/Supplier;", bsm,
                org.objectweb.asm.Type.getType("()Ljava/lang/Object;"), new org.objectweb.asm.Handle(H_NEWINVOKESPECIAL, shell.name, "<init>", "()V", false),
                org.objectweb.asm.Type.getType("()Lreg/RegistrateProvider;")));
        clinit.instructions.add(new InsnNode(POP));
        clinit.instructions.add(new InsnNode(RETURN));
        type.methods.add(clinit);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode n : List.of(iface, shell, type)) h.add(n);

        List<String> findings = KeptCheck1201.check(Map.of(type.name, bytes(type)), Set.of("reg/Kept"), Map.of(shell.name, shell), Set.of(), s -> false, h);
        assertTrue(findings.stream().anyMatch(f -> f.contains("lambda returning reg.RegistrateItemModelProvider as reg.RegistrateProvider")), findings.toString());

        shell.interfaces.add(iface.name);
        List<String> fixed = KeptCheck1201.check(Map.of(type.name, bytes(type)), Set.of("reg/Kept"), Map.of(shell.name, shell), Set.of(), s -> false, h);
        assertTrue(fixed.isEmpty(), fixed.toString());
    }
}
