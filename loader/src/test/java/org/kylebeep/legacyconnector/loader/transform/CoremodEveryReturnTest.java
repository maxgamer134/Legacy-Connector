package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** A hook in front of every return of a method is listed once as what the method does last; one behind a single return is not. */
class CoremodEveryReturnTest {
    private static final String OWNER = "net/minecraft/client/renderer/RenderBlocks", NAME = "func_100000_x", DESC = "(Lnet/minecraft/block/Block;I)Z";

    /** Three ways out of a method, each with {@code last} in front of it where {@code at} says so. */
    private static ClassNode method(IntPredicate at, Consumer<MethodNode> last) {
        ClassNode n = new ClassNode();
        n.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, OWNER, null, "java/lang/Object", null);
        MethodNode m = (MethodNode) n.visitMethod(Opcodes.ACC_PUBLIC, NAME, DESC, null, null);
        Label second = new Label(), third = new Label();
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitJumpInsn(Opcodes.IFNE, second);
        m.visitInsn(Opcodes.ICONST_0);
        if (at.test(0)) last.accept(m);
        m.visitInsn(Opcodes.IRETURN);
        m.visitLabel(second);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitJumpInsn(Opcodes.IFLT, third);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, OWNER, "func_100001_y", "(Lnet/minecraft/block/Block;)Z", false);
        if (at.test(1)) last.accept(m);
        m.visitInsn(Opcodes.IRETURN);
        m.visitLabel(third);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        if (at.test(2)) last.accept(m);
        m.visitInsn(Opcodes.IRETURN);
        return n;
    }

    private static void joined(MethodNode m) {
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "mod/Hooks", "more", "(Lnet/minecraft/client/renderer/RenderBlocks;Lnet/minecraft/block/Block;)Z", false);
        m.visitInsn(Opcodes.IOR);
    }

    private static List<String> found(IntPredicate at, Consumer<MethodNode> last) {
        return CoremodHookDiscovery.everyReturn(method(i -> false, m -> {}), method(at, last)).stream().map(h -> CoremodHookScan.line(h, "", "1.7.10")).toList();
    }

    private static final String PLACE = OWNER + "." + NAME + DESC + "#every-return\tmod/Hooks\t";

    @Test
    void aHookAtEveryReturnIsListedOnceWithWhatJoinsItsAnswer() {
        assertEquals(List.of(PLACE + "more\t(Lnet/minecraft/client/renderer/RenderBlocks;Lnet/minecraft/block/Block;)Z\tior"), found(i -> true, CoremodEveryReturnTest::joined));
    }

    @Test
    void oneThatIsGivenTheResultIsToo() {
        assertEquals(List.of(PLACE + "other\t(ZLnet/minecraft/block/Block;)Z\t"), found(i -> true, m -> {
            m.visitVarInsn(Opcodes.ALOAD, 1);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "mod/Hooks", "other", "(ZLnet/minecraft/block/Block;)Z", false);
        }));
    }

    @Test
    void oneOfSomeReturnsOnlyIsNot() {
        for (int k = 0; k < 3; k++) {
            int left = k;
            assertEquals(List.of(), found(i -> i != left, CoremodEveryReturnTest::joined), "not at return " + k);
        }
    }

    /** The places of the single returns stay in the list: a hook that has one there keeps it. */
    @Test
    void theListHoldsBoth() {
        var change = new CoremodHookScan.Change("mod.Transformer", OWNER, false, method(i -> false, m -> {}), method(i -> true, CoremodEveryReturnTest::joined));
        var sites = CoremodHookScan.hooks(List.of(change)).stream().map(h -> h.site().substring(h.site().indexOf('#'))).toList();
        assertTrue(sites.contains("#every-return") && sites.contains("#after:iconst_0") && sites.size() == 4, sites.toString());
    }
}
