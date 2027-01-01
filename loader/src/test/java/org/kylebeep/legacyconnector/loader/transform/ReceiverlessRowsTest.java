package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

/** Rows of methods that were static in one version and belong to the object in another: the helper gets the arguments and the object is gone from the stack. */
class ReceiverlessRowsTest implements Opcodes {
    private static final String TEXTURE = "net/minecraft/client/renderer/texture/HttpTexture", IMAGE = "Lcom/mojang/blaze3d/platform/NativeImage;";

    /** How many values lie on the stack where the method returns, after a call of {@code owner.name} was migrated. */
    private static int leftOver(String version, int opcode, String owner, String name, String desc, String helper) throws AnalyzerException {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = "test/Caller";
        n.superName = "java/lang/Object";
        String receiver = opcode == INVOKESTATIC ? "" : "L" + owner + ";";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "call", "(" + receiver + desc.substring(1, desc.indexOf(')')) + ")V", null, null);
        int slot = 0;
        for (Type a : Type.getArgumentTypes(m.desc)) {
            m.visitVarInsn(a.getOpcode(ILOAD), slot);
            slot += a.getSize();
        }
        m.visitMethodInsn(opcode, owner, name, desc, false);
        Type ret = Type.getReturnType(desc);
        if (ret.getSort() != Type.VOID) m.visitInsn(ret.getSize() == 2 ? POP2 : POP);
        m.visitInsn(RETURN);
        m.visitMaxs(slot + 4, slot);
        n.methods.add(m);
        Mc1201Migration.apply(n, new Mc1201Hierarchy().add(n), Mc1201Tables.forSource(version));
        boolean called = false;
        int end = -1;
        Frame<BasicValue>[] frames = new Analyzer<>(new BasicInterpreter()).analyze(n.name, m);
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode c && c.getOpcode() == INVOKESTATIC && c.owner.endsWith(helper)) called = true;
            if (in.getOpcode() == RETURN) end = frames[m.instructions.indexOf(in)].getStackSize();
        }
        assertTrue(called, version + ": the call goes to " + helper);
        return end;
    }

    @Test
    void theSkinHelperTakesTheImageOfTheStaticMethod() throws AnalyzerException {
        assertEquals(0, leftOver("1.16.5", INVOKESTATIC, TEXTURE, "processLegacySkin", "(" + IMAGE + ")" + IMAGE, "ClientCompat"));
    }

    @Test
    void theObjectUnderSeveralArgumentsGoesToo() throws AnalyzerException {
        assertEquals(0, leftOver("1.14.4", INVOKEVIRTUAL, "net/minecraft/world/level/block/NetherPortalBlock", "getPortalShape",
                "(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/pattern/BlockPattern$BlockPatternMatch;",
                "Portals1152"));
    }
}
