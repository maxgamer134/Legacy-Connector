package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A class literal of a mixin that left its config, read only for its name, becomes the name: loading it would throw. */
class DroppedMixinNames1201Test {
    @Test
    void nameOfADroppedMixinIsAConstant() {
        ClassNode c = new ClassNode();
        c.name = "mod/Main";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "init", "()V", null, null);
        m.instructions.add(new LdcInsnNode(Type.getObjectType("mod/mixin/Thing$Accessor")));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getName", "()Ljava/lang/String;", false));
        m.instructions.add(new LdcInsnNode(Type.getObjectType("mod/mixin/Kept")));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getSimpleName", "()Ljava/lang/String;", false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        c.methods.add(m);
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.droppedClasses.add("mod/mixin/Thing$Accessor");
        assertEquals(1, Mixin1201.droppedClassNames(List.of(c), st));
        assertEquals("mod.mixin.Thing$Accessor", ((LdcInsnNode) m.instructions.get(0)).cst);
        assertEquals(Type.getObjectType("mod/mixin/Kept"), ((LdcInsnNode) m.instructions.get(1)).cst);
        assertEquals(5 - 1, m.instructions.size());
    }
}
