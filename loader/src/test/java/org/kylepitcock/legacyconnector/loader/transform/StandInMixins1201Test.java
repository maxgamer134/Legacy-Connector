package org.kylepitcock.legacyconnector.loader.transform;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** {@link StandInMixins1201}: a mixin into a stand-in's old class forwards its methods to the stand-in when the table covers all of them. */
class StandInMixins1201Test {
    private static final String STAND_IN = "org/kylepitcock/legacyconnector/v1_20_1/migrate/CompatBufferBuilder";

    private static ClassNode mixin(String extraMethod) {
        ClassNode n = new ClassNode();
        n.name = "lib/mixin/BufferMixin";
        FieldNode f = new FieldNode(Opcodes.ACC_PRIVATE, "vertices", "I", null, null);
        f.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(f);
        MethodNode get = new MethodNode(Opcodes.ACC_PUBLIC, "flywheel$getVertices", "()I", null, null);
        get.instructions.add(new InsnNode(Opcodes.ICONST_0));
        get.instructions.add(new InsnNode(Opcodes.IRETURN));
        n.methods.add(get);
        if (extraMethod != null) n.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, extraMethod, "()V", null, null));
        return n;
    }

    @Test
    void coveredMixinForwards() {
        ClassNode n = mixin(null);
        assertTrue(StandInMixins1201.adapt(n, List.of(STAND_IN)));
        assertTrue(n.fields.isEmpty());
        MethodInsnNode call = null;
        for (var in : n.methods.get(0).instructions) if (in instanceof MethodInsnNode m) call = m;
        assertNotNull(call);
        assertEquals(STAND_IN, call.owner);
        assertEquals("writtenVertices", call.name);
    }

    @Test
    void uncoveredMethodKeepsTheDrop() {
        assertFalse(StandInMixins1201.adapt(mixin("somethingElse"), List.of(STAND_IN)));
        assertFalse(StandInMixins1201.adapt(mixin(null), List.of("org/kylepitcock/legacyconnector/v1_20_1/migrate/Other")));
    }
}
