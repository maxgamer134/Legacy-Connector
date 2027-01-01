package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** A 1.16.5 mod's questions about the cauldron, empty or filled, go to the layer; what it does with the empty one stays. */
class Cauldron1165PassTest implements Opcodes {
    private static final String BLOCK = "net/minecraft/world/level/block/Block", CAULDRON = "net/minecraft/world/level/block/CauldronBlock",
            STATE = "net/minecraft/world/level/block/state/BlockState";

    private static List<String> after(java.util.function.Consumer<MethodNode> body) {
        ClassNode node = new ClassNode();
        node.name = "mod/Uses";
        MethodNode m = new MethodNode(ACC_STATIC, "use", "(L" + BLOCK + ";L" + STATE + ";)V", null, null);
        body.accept(m);
        m.visitInsn(RETURN);
        node.methods.add(m);
        Cauldron1165Pass.apply(node);
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name + c.desc);
            if (in instanceof FieldInsnNode f) out.add(f.name);
            if (in instanceof TypeInsnNode t) out.add(t.getOpcode() + " " + t.desc);
            if (in instanceof JumpInsnNode j) out.add(String.valueOf(j.getOpcode()));
        }
        return out;
    }

    private static void cauldron(MethodNode m) {
        m.visitFieldInsn(GETSTATIC, "net/minecraft/world/level/block/Blocks", "CAULDRON", "L" + BLOCK + ";");
    }

    private static void compared(MethodNode m, int opcode) {
        Label end = new Label();
        m.visitVarInsn(ALOAD, 0);
        cauldron(m);
        m.visitJumpInsn(opcode, end);
        m.visitLabel(end);
    }

    @Test
    void theOtherOrderAndEqualsAreAskedTheSame() {
        String same = "CauldronLevel1165.sameBlock(Ljava/lang/Object;Ljava/lang/Object;)Z", equal = "CauldronLevel1165.equalBlocks(Ljava/lang/Object;Ljava/lang/Object;)Z";
        assertEquals(List.of("CAULDRON", same, String.valueOf(IFEQ)), after(m -> {
            Label end = new Label();
            cauldron(m);
            m.visitVarInsn(ALOAD, 0);
            m.visitJumpInsn(IF_ACMPNE, end);
            m.visitLabel(end);
        }));
        assertEquals(List.of("CAULDRON", equal), after(m -> {
            m.visitVarInsn(ALOAD, 0);
            cauldron(m);
            m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Object", "equals", "(Ljava/lang/Object;)Z", false);
            m.visitInsn(POP);
        }));
        // a method that does not name the cauldron compares as before
        assertEquals(List.of(String.valueOf(IF_ACMPEQ)), after(m -> {
            Label end = new Label();
            m.visitVarInsn(ALOAD, 0);
            m.visitVarInsn(ALOAD, 0);
            m.visitJumpInsn(IF_ACMPEQ, end);
            m.visitLabel(end);
        }));
    }

    @Test
    void theBlockIsAskedByTheLayer() {
        String is = "CauldronLevel1165.isCauldron(Ljava/lang/Object;)Z";
        assertEquals(List.of(is, String.valueOf(IFNE)), after(m -> compared(m, IF_ACMPEQ)));
        assertEquals(List.of(is, String.valueOf(IFEQ)), after(m -> compared(m, IF_ACMPNE)));
        assertEquals(List.of("CauldronLevel1165.isCauldronState(L" + STATE + ";)Z"), after(m -> {
            m.visitVarInsn(ALOAD, 1);
            cauldron(m);
            m.visitMethodInsn(INVOKEVIRTUAL, STATE, "is", "(L" + BLOCK + ";)Z", false);
            m.visitInsn(POP);
        }));
    }

    @Test
    void theClassIsAskedByTheLayer() {
        for (int opcode : new int[] {INSTANCEOF, CHECKCAST}) {
            assertEquals(List.of(opcode == INSTANCEOF ? "CauldronLevel1165.isCauldronBlock(Ljava/lang/Object;)Z" : "CauldronLevel1165.asCauldron(Ljava/lang/Object;)L" + CAULDRON + ";"),
                    after(m -> {
                        m.visitVarInsn(ALOAD, 0);
                        m.visitTypeInsn(opcode, CAULDRON);
                        m.visitInsn(POP);
                    }));
        }
    }

    @Test
    void whatIsDoneWithTheEmptyCauldronStays() {
        assertEquals(List.of("CAULDRON", "Block.defaultBlockState()L" + STATE + ";"), after(m -> {
            cauldron(m);
            m.visitMethodInsn(INVOKEVIRTUAL, BLOCK, "defaultBlockState", "()L" + STATE + ";", false);
            m.visitInsn(POP);
        }));
        assertEquals(List.of(INSTANCEOF + " mod/OwnCauldron"), after(m -> {
            m.visitVarInsn(ALOAD, 0);
            m.visitTypeInsn(INSTANCEOF, "mod/OwnCauldron");
            m.visitInsn(POP);
        }));
    }
}
