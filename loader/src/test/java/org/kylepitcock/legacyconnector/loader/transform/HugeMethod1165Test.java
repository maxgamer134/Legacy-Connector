package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Big 1.16 model constructors (thousands of {@code addBox} calls on code-built parts) must still fit the JVM's 64 KB code limit after stage A1:
 * the client receiver cast parked every argument in fresh locals past 255 (four-byte wide loads and stores), which made them three times larger.
 */
class HugeMethod1165Test {
    private static final String PART = "net/minecraft/client/model/geom/ModelPart";

    /** A model constructor close to the limit: {@code this.part.addBox(nine floats)} over and over, with enough distinct floats for wide constants. */
    private static ClassNode hugeModel(int calls) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/client/HugeModel";
        node.superName = "java/lang/Object";
        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "part", "L" + PART + ";", null, null));
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        for (int c = 0; c < calls; c++) {
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "part", "L" + PART + ";"));
            for (int a = 0; a < 9; a++) m.instructions.add(new LdcInsnNode(1.5F + (c * 9 + a) % 700));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, PART, "addBox", "(FFFFFFFFF)V", false));
        }
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 10;
        m.maxLocals = 1;
        node.methods.add(m);
        return node;
    }

    private static int codeSize(ClassNode node) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(w);
        return w.toByteArray().length;
    }

    @Test
    void hugeModelConstructorStaysUnderTheCodeLimit() {
        ClassNode node = hugeModel(1700);
        int before = codeSize(node);
        assertTrue(before > 50_000, "the synthetic constructor is close to the limit: " + before);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.load(ForwardStage.A1_1165));
        MethodNode init = node.methods.get(0);
        long helperCalls = Arrays.stream(init.instructions.toArray())
                .filter(i -> i instanceof MethodInsnNode mi && mi.name.equals("addBox") && mi.getOpcode() == Opcodes.INVOKESTATIC).count();
        assertEquals(1700, helperCalls, "every addBox reaches the parts helper");
        long casts = Arrays.stream(init.instructions.toArray()).filter(i -> i instanceof TypeInsnNode t && t.getOpcode() == Opcodes.CHECKCAST).count();
        assertEquals(0, casts, "the receiver is already a ModelPart: no cast, no parked arguments");
        assertDoesNotThrow(() -> codeSize(node), "the translated constructor still fits 64 KB");
    }

    @Test
    void parkedArgumentsShareOneSpillArea() {
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "draw", "()V", null, null);
        m.maxLocals = 3;
        for (int c = 0; c < 2; c++) {
            m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
            m.instructions.add(new InsnNode(Opcodes.FCONST_0));
            m.instructions.add(new InsnNode(Opcodes.FCONST_1));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/client/player/LocalPlayer", "turn", "(FF)V", false));
        }
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        for (var in : m.instructions.toArray()) {
            if (in instanceof MethodInsnNode call) Mc1201Migration.castClientReceiver(m, call, "net/minecraft/world/entity/Entity");
        }
        int[] slots = Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof VarInsnNode).mapToInt(i -> ((VarInsnNode) i).var).distinct().sorted().toArray();
        assertEquals("[3, 4]", Arrays.toString(slots), "both call sites park their two floats in the same two locals");
        assertEquals(5, m.maxLocals);
        // something else takes a local after the area: the next call site starts a new area behind it
        m.maxLocals = 6;
        assertEquals(6, Mc1201Migration.spillBase(m, 2));
        assertEquals(8, m.maxLocals);
    }
}
