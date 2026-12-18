package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A dynamic pack that answers its pack section only for "the" serializer: its instanceof check and cast go through the stand-in's helpers. */
class PackSerializerCheck1192Test {
    private static final String STAND_IN = "org/kylepitcock/legacyconnector/v1_19_2/migrate/PackMetadataSectionSerializer1192";

    @Test
    void instanceChecksAndCastsOfTheStandInAcceptTheGamesType() {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "m/DynamicPack";
        n.superName = "java/lang/Object";
        n.interfaces = new ArrayList<>();
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "section", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new TypeInsnNode(Opcodes.INSTANCEOF, STAND_IN));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, STAND_IN));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        n.methods.add(m);
        Mc1201Migration.apply(n, new Mc1201Hierarchy().add(n));
        List<String> calls = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof TypeInsnNode ti) calls.add("type " + ti.desc);
            if (in instanceof MethodInsnNode mi) calls.add(mi.owner + "." + mi.name + mi.desc);
        }
        assertEquals(List.of(STAND_IN + ".isInstance(Ljava/lang/Object;)Z", STAND_IN + ".cast(Ljava/lang/Object;)L" + STAND_IN + ";"), calls);
    }
}
