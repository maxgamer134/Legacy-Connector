package org.kylebeep.legacyconnector.originalcheck;

import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** The words of Forge's access files. */
public final class Access {
    private Access() {}

    /** Never less open than it was. */
    public static int open(int access, String words) {
        if (words == null) return access;
        int all = Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE;
        if (words.startsWith("public")) access = access & ~all | Opcodes.ACC_PUBLIC;
        else if (words.startsWith("protected") && (access & Opcodes.ACC_PUBLIC) == 0) access = access & ~all | Opcodes.ACC_PROTECTED;
        return words.endsWith("-f") ? access & ~Opcodes.ACC_FINAL : access;
    }

    /** Where the code would end the program it throws: an old start that gave up would otherwise end the check without a word. */
    public static MethodVisitor noEnd(MethodVisitor next) {
        return next == null ? null : new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean isInterface) {
                boolean system = owner.equals("java/lang/System") && name.equals("exit");
                if (!system && !(owner.equals("java/lang/Runtime") && (name.equals("exit") || name.equals("halt")))) {
                    super.visitMethodInsn(opcode, owner, name, desc, isInterface);
                    return;
                }
                super.visitInsn(system ? Opcodes.POP : Opcodes.POP2);
                super.visitInsn(Opcodes.ACONST_NULL);
                super.visitLdcInsn("the original would have ended the program here");
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "java/util/Objects", "requireNonNull", "(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;", false);
                super.visitInsn(Opcodes.POP);
            }
        };
    }
}
