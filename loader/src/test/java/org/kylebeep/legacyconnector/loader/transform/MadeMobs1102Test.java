package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.objectweb.asm.Opcodes.*;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A mob made by its class in a jar for 1.8 to 1.10 is marked once it is constructed. */
class MadeMobs1102Test {
    private static final String P = "legacyconnector/v1_12_2/net/minecraft/", HORSE = P + "entity/passive/EntityHorse";

    private static ClassNode making(String type, boolean fresh) {
        var c = new ClassNode();
        c.version = V1_8;
        c.name = "mod/Horse";
        c.superName = HORSE;
        var m = new MethodNode(ACC_PUBLIC, "m", "()V", null, null);
        m.maxStack = 3;
        if (fresh) {
            m.instructions.add(new TypeInsnNode(NEW, type));
            m.instructions.add(new InsnNode(DUP));
        } else {
            m.instructions.add(new VarInsnNode(ALOAD, 0));
        }
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, type, "<init>", "(L" + P + "world/World;)V", false));
        m.instructions.add(new InsnNode(RETURN));
        c.methods.add(m);
        return c;
    }

    private static int marked(ClassNode c, LegacyVersion v) {
        return MadeMobs1102.apply(c, new Hierarchy(new ShimIndex(Map.of()), null, Map.of(), LegacyVersion.V1_12_2), v);
    }

    @Test
    void markedAfterItsConstructor() {
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_8_9, LegacyVersion.V1_9_4, LegacyVersion.V1_10_2}) {
            var c = making(HORSE, true);
            assertEquals(1, marked(c, v), v.id());
            var code = c.methods.get(0).instructions;
            assertEquals(DUP, code.get(4).getOpcode());
            assertEquals("madeThen", ((MethodInsnNode) code.get(5)).name);
            assertEquals(4, c.methods.get(0).maxStack);
        }
    }

    @Test
    void nothingElse() {
        assertEquals(0, marked(making(HORSE, true), LegacyVersion.V1_12_2), "1.11 has a class for each");
        assertEquals(0, marked(making(HORSE, false), LegacyVersion.V1_10_2), "super(world) of a mod's own horse");
        assertEquals(0, marked(making(P + "entity/passive/EntityPig", true), LegacyVersion.V1_10_2));
    }
}
