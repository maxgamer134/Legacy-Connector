package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** {@code GameEvent.getNotificationRadius()}, a record accessor since 1.20.5, in every version that has game events. */
class GameEventRadiusRow1201Test implements Opcodes {
    private static final String EVENT = "net/minecraft/world/level/gameevent/GameEvent";

    @Test
    void theRadiusIsTheRecordsAccessor() {
        for (String source : List.of("1.17.1", "1.18.1", "1.18.2", "1.19.2", "1.20.1")) {
            ClassNode node = new ClassNode();
            node.version = V17;
            node.access = ACC_PUBLIC;
            node.name = "mod/Dancer";
            node.superName = "java/lang/Object";
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "radius", "(L" + EVENT + ";)I", null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, EVENT, "getNotificationRadius", "()I", false));
            m.instructions.add(new InsnNode(IRETURN));
            m.maxStack = m.maxLocals = 1;
            node.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(node);
            Mc1201Migration.apply(node, h, Mc1201Tables.forSource(source));
            assertEquals(List.of(EVENT + ".notificationRadius()I"), Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode)
                    .map(i -> (MethodInsnNode) i).map(i -> i.owner + "." + i.name + i.desc).toList(), source);
        }
    }

    /** 1.20.1's event carried its name: the constructor keeps it and {@code getName} answers it. */
    @Test
    void theNameGoesThroughTheLayer() {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = "mod/Events";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "name", "()Ljava/lang/String;", null, null);
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(NEW, EVENT));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("hum"));
        m.instructions.add(new org.objectweb.asm.tree.IntInsnNode(BIPUSH, 16));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, EVENT, "<init>", "(Ljava/lang/String;I)V", false));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, EVENT, "getName", "()Ljava/lang/String;", false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 4;
        m.maxLocals = 0;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.get());
        assertEquals(List.of("newGameEvent", "gameEventName"), Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode)
                .map(i -> ((MethodInsnNode) i).name).toList());
    }
}
