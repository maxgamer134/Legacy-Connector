package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Puts a runtime hook in front of a whole method without touching its code: the method is renamed to {@code name + SUFFIX} (made private,
 * its body and frames unchanged) and a new method of the original name, descriptor and access calls the hook with {@code this} (as Object,
 * for an instance method) and every argument. The hook decides, and runs the original through
 * {@code org.kylepitcock.legacyconnector.compat.mods.ports.Original} when it should. Used where a fix must return early (a check that
 * needs a branch) but the rest of the method stays the mod's own.
 */
final class Wrap {
    /** Appended to the name of the wrapped original; {@code Original} looks it up by this name. */
    static final String SUFFIX = "$lcOriginal";

    private Wrap() {}

    /**
     * Wraps {@code m} of {@code c}; false (and nothing changed) when it is abstract or native, or was wrapped already. {@code hookDesc} is
     * the hook's descriptor: Object for {@code this} and for mod types, the method's own argument types otherwise. With {@code passOwner}
     * the hook gets {@code c} itself (a {@code Class}) first, so a static method's hook can reach the original without a mod object.
     */
    static boolean method(ClassNode c, MethodNode m, String hookClass, String hookName, String hookDesc, boolean passOwner) {
        if (m == null || (m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) return false;
        String renamed = m.name + SUFFIX;
        for (MethodNode other : c.methods) if (other.name.equals(renamed) && other.desc.equals(m.desc)) return false;
        String[] exceptions = m.exceptions == null ? null : m.exceptions.toArray(new String[0]);
        MethodNode wrapper = new MethodNode(m.access & ~Opcodes.ACC_SYNTHETIC, m.name, m.desc, m.signature, exceptions);
        // annotations (event subscriptions and the like) belong to the method callers see
        wrapper.visibleAnnotations = m.visibleAnnotations;
        wrapper.invisibleAnnotations = m.invisibleAnnotations;
        wrapper.visibleParameterAnnotations = m.visibleParameterAnnotations;
        wrapper.invisibleParameterAnnotations = m.invisibleParameterAnnotations;
        m.visibleAnnotations = null;
        m.invisibleAnnotations = null;
        m.visibleParameterAnnotations = null;
        m.invisibleParameterAnnotations = null;
        m.name = renamed;
        m.access = (m.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC;

        boolean isStatic = (wrapper.access & Opcodes.ACC_STATIC) != 0;
        int var = 0;
        int stack = 0;
        if (passOwner) {
            wrapper.instructions.add(new LdcInsnNode(Type.getObjectType(c.name)));
            stack++;
        }
        if (!isStatic) {
            wrapper.instructions.add(new VarInsnNode(Opcodes.ALOAD, var++));
            stack++;
        }
        for (Type t : Type.getArgumentTypes(wrapper.desc)) {
            wrapper.instructions.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), var));
            var += t.getSize();
            stack += t.getSize();
        }
        wrapper.instructions.add(Asm.hook(hookClass, hookName, hookDesc));
        Type ret = Type.getReturnType(wrapper.desc);
        if ((ret.getSort() == Type.OBJECT || ret.getSort() == Type.ARRAY) && !Type.getReturnType(hookDesc).equals(ret)) {
            wrapper.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, ret.getInternalName()));
        }
        wrapper.instructions.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        wrapper.maxStack = Math.max(stack, ret.getSize());
        wrapper.maxLocals = var;
        c.methods.add(wrapper);
        return true;
    }
}
