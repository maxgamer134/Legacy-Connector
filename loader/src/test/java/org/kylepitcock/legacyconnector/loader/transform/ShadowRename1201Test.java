package org.kylepitcock.legacyconnector.loader.transform;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** {@link Mixin1201#renameShadowMembers}: a shadow of a renamed target field follows the rename, with the mixin's own references. */
class ShadowRename1201Test {
    @Test
    void shadowOfRenamedFieldFollows() {
        ClassNode n = new ClassNode();
        n.name = "mod/mixin/MapDataMixin";
        FieldNode x = new FieldNode(Opcodes.ACC_PUBLIC, "x", "I", null, null);
        x.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        FieldNode own = new FieldNode(Opcodes.ACC_PRIVATE, "x2", "I", null, null);
        n.fields.add(x);
        n.fields.add(own);
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "read", "()I", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        FieldInsnNode get = new FieldInsnNode(Opcodes.GETFIELD, n.name, "x", "I");
        m.instructions.add(get);
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        n.methods.add(m);
        int renamed = Mixin1201.renameShadowMembers(n, List.of("net/minecraft/world/level/saveddata/maps/MapItemSavedData"), Mc1201Tables.get());
        assertEquals(1, renamed);
        assertEquals("centerX", x.name);
        assertEquals("centerX", get.name);
        assertEquals("x2", own.name);
    }
}
