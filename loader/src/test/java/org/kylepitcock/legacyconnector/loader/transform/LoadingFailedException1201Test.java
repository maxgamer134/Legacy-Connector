package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge 1.20.1's {@code LoadingFailedException} (the client mod loader's error, read by mods through an accessor) is NeoForge's {@code ModLoadingException},
 * the type of the same field in 1.21.1; its {@code getErrors()} lists one exception per issue.
 */
class LoadingFailedException1201Test implements Opcodes {
    private static final String MLE = "net/neoforged/fml/ModLoadingException";

    @Test
    void theClassIsNeoForgesModLoadingException() throws Exception {
        try (var in = ForwardStage.D_1201.open("forge-fml-renames.tsv")) {
            assertTrue(new String(in.readAllBytes(), StandardCharsets.UTF_8).contains("net/minecraftforge/fml/LoadingFailedException\t" + MLE));
        }
    }

    @Test
    void getErrorsGoesToTheHelper() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/ClientUtils";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "errors", "(L" + MLE + ";)Ljava/util/List;", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, MLE, "getErrors", "()Ljava/util/List;", false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxLocals = 1;
        m.maxStack = 1;
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
        MethodInsnNode call = null;
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) call = c;
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals("org/kylepitcock/legacyconnector/v1_20_1/migrate/ApiCompat", call.owner);
        assertEquals("loadingErrors", call.name);
    }
}
