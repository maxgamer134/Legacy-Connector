package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** An older mod's ModList.isLoaded, in a pack with side-by-side copies, is asked with the mod's version (#659). */
class OlderCopyQuestion1201Test {
    private static ClassNode asking() {
        ClassNode node = new ClassNode();
        node.name = "example/Mod";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "ask", "(Lnet/neoforged/fml/ModList;)Z", null, null);
        m.instructions.add(new LdcInsnNode("lib"));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "legacyconnector/v1_20_1/Early1201", "modListIsLoaded",
                "(Lnet/neoforged/fml/ModList;Ljava/lang/String;)Z", false));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        m.maxStack = 2;
        node.methods.add(m);
        return node;
    }

    @Test
    void anOlderModsQuestionCarriesItsVersion() {
        ClassNode node = asking();
        assertEquals(1, Forge1201Transformer.askAboutOlderCopy(node, LegacyVersion.V1_18_2));
        MethodNode m = node.methods.get(0);
        assertEquals("1.18.2", ((LdcInsnNode) m.instructions.get(1)).cst);
        MethodInsnNode call = (MethodInsnNode) m.instructions.get(2);
        assertEquals("olderModListIsLoaded", call.name);
        assertEquals("(Lnet/neoforged/fml/ModList;Ljava/lang/String;Ljava/lang/String;)Z", call.desc);
        assertEquals(3, m.maxStack);
    }

    @Test
    void otherVersionsKeepTheirCall() {
        assertEquals(0, Forge1201Transformer.askAboutOlderCopy(asking(), LegacyVersion.V1_20_1));
        assertEquals(0, Forge1201Transformer.askAboutOlderCopy(asking(), LegacyVersion.V1_16_5));
    }
}
