package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.HashMap;
import java.util.Map;

/**
 * The fields a mixin adds to the objects of a Minecraft class (what a handler at the start of a method notes for the one at its end), for its handlers that
 * are copied out of it ({@link VanillaMixinHooks}). The mixin is still applied to the layer's class, so the value is where it was, in the object: the mixin
 * gets an interface with a getter and a setter per field, and the copies ask the object through it. What stays in the mixin sees the same values. A static
 * field of the mixin is one of the patched class then, and is asked for in the same way: a copy without an object has none to ask.
 */
final class MixinFields {
    private static final String GET = "lc$get$", SET = "lc$set$";
    private final ClassNode mixin;
    private final ClassNode access = new ClassNode();
    private final String suffix;

    MixinFields(ClassNode mixin, String hooks) {
        this.mixin = mixin;
        access.visit(mixin.version, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, hooks + "__fields", null, "java/lang/Object", null);
        suffix = "$" + Integer.toHexString(hooks.hashCode()); // two mixins can add fields of one name to a class
    }

    /** Whether a class of copied handlers has one that uses such a field. */
    static boolean usedBy(ClassNode hooks) {
        for (MethodNode m : hooks.methods) if (m.name.startsWith(GET) || m.name.startsWith(SET)) return true;
        return false;
    }

    /**
     * What stands for an access of the mixin's own field {@code f} in a copy, whose objects are typed {@code target}: a call that takes the object, and for a
     * write the value after it. For a static field the object comes last, as the value is there before it.
     */
    AbstractInsnNode access(FieldInsnNode f, ClassNode hooks, String target) {
        boolean read = f.getOpcode() == Opcodes.GETFIELD || f.getOpcode() == Opcodes.GETSTATIC, last = f.getOpcode() == Opcodes.PUTSTATIC;
        Type type = Type.getType(f.desc), object = Type.getObjectType(target);
        String name = (read ? GET : SET) + f.name + suffix;
        String desc = read ? Type.getMethodDescriptor(type) : Type.getMethodDescriptor(Type.VOID_TYPE, type);
        String helper = read ? Type.getMethodDescriptor(type, object)
                : last ? Type.getMethodDescriptor(Type.VOID_TYPE, type, object) : Type.getMethodDescriptor(Type.VOID_TYPE, object, type);
        if (!has(access, name, desc)) {
            access.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, name, desc, null, null));
            if (!mixin.interfaces.contains(access.name)) mixin.interfaces.add(access.name);
            MethodNode own = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
            if (f.getOpcode() == Opcodes.GETFIELD || f.getOpcode() == Opcodes.PUTFIELD) own.visitVarInsn(Opcodes.ALOAD, 0);
            if (!read) own.visitVarInsn(type.getOpcode(Opcodes.ILOAD), 1);
            own.visitFieldInsn(f.getOpcode(), mixin.name, f.name, f.desc);
            own.visitInsn(read ? type.getOpcode(Opcodes.IRETURN) : Opcodes.RETURN);
            own.visitMaxs(1 + type.getSize(), read ? 1 : 1 + type.getSize());
            mixin.methods.add(own);
        }
        if (!has(hooks, name, helper)) {
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, helper, null, null);
            m.visitVarInsn(Opcodes.ALOAD, last ? type.getSize() : 0);
            m.visitTypeInsn(Opcodes.CHECKCAST, access.name);
            if (!read) m.visitVarInsn(type.getOpcode(Opcodes.ILOAD), last ? 0 : 1);
            m.visitMethodInsn(Opcodes.INVOKEINTERFACE, access.name, name, desc, true);
            m.visitInsn(read ? type.getOpcode(Opcodes.IRETURN) : Opcodes.RETURN);
            m.visitMaxs(1 + type.getSize(), read ? 1 : 1 + type.getSize());
            hooks.methods.add(m);
        }
        return new MethodInsnNode(Opcodes.INVOKESTATIC, hooks.name, name, helper, false);
    }

    /** The interface and the mixin that has it now; nothing when no copy uses a field. */
    Map<String, byte[]> classes() {
        Map<String, byte[]> out = new HashMap<>();
        if (access.methods.isEmpty()) return out;
        for (ClassNode n : new ClassNode[] {access, mixin}) {
            ClassWriter w = new ClassWriter(0);
            n.accept(w);
            out.put(n.name, w.toByteArray());
        }
        return out;
    }

    private static boolean has(ClassNode in, String name, String desc) {
        for (MethodNode m : in.methods) if (m.name.equals(name) && m.desc.equals(desc)) return true;
        return false;
    }
}
