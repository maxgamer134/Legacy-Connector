package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A mod's answer to a question 1.21.1's final method no longer passes on, and Forge's tracker of forced chunks. */
class OldAnswers1201RowsTest implements Opcodes {
    private static ClassNode type(String superName) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/Diver";
        n.superName = superName;
        return n;
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new java.util.ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) out.add(c.name);
        return out;
    }

    @Test
    void theOverrideOfTheBreathIsAskedByTheLayer() {
        ClassNode n = type("net/minecraft/world/entity/animal/Cow");
        MethodNode m = new MethodNode(ACC_PUBLIC, "canBreatheUnderwater", "()Z", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, "net/minecraft/world/entity/animal/Cow", "canBreatheUnderwater", "()Z", false));
        m.instructions.add(new InsnNode(IRETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        n.methods.add(m);
        Mc1201Migration.apply(n, new Mc1201Hierarchy().add(n), Mc1201Tables.get());
        assertEquals("lc$breathesUnderwater", m.name);
        assertEquals(List.of("lc$breathesUnderwater"), calls(m));
    }

    @Test
    void theForcedChunksComeInForgesTracker() {
        String data = "net/minecraft/world/level/ForcedChunksSavedData", tracker = "Llegacyconnector/v1_20_1/net/minecraftforge/common/world/ForgeChunkManager$TicketTracker;";
        ClassNode n = type("java/lang/Object");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "ask", "(L" + data + ";)V", null, null);
        for (String name : List.of("getBlockForcedChunks", "getEntityForcedChunks")) {
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, data, name, "()" + tracker, false));
            m.instructions.add(new InsnNode(POP));
        }
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        n.methods.add(m);
        Mc1201Migration.apply(n, new Mc1201Hierarchy().add(n), Mc1201Tables.get());
        assertEquals(List.of("blockForcedChunks", "entityForcedChunks"), calls(m));
    }

    /** What a mod reads an entity from passes the layer on its way into the game. */
    @Test
    void theDataAnEntityIsMadeOfIsBroughtIntoTodaysForm() {
        String tag = "Lnet/minecraft/nbt/CompoundTag;", level = "Lnet/minecraft/world/level/Level;";
        for (String[] c : new String[][] {{"create", "(" + tag + level + ")Ljava/util/Optional;", "present"},
                {"loadEntityRecursive", "(" + tag + level + "Ljava/util/function/Function;)Lnet/minecraft/world/entity/Entity;", "present"},
                {"loadEntitiesRecursive", "(Ljava/util/List;" + level + ")Ljava/util/stream/Stream;", "presentAll"}}) {
            ClassNode n = type("java/lang/Object");
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "ask", c[1], null, null);
            int args = org.objectweb.asm.Type.getArgumentTypes(c[1]).length;
            for (int i = 0; i < args; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
            m.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/world/entity/EntityType", c[0], c[1], false));
            m.instructions.add(new InsnNode(ARETURN));
            m.maxStack = m.maxLocals = args;
            n.methods.add(m);
            Mc1201Migration.apply(n, new Mc1201Hierarchy().add(n), Mc1201Tables.get());
            assertEquals(List.of(c[2], c[0]), calls(m));
        }
    }
}
