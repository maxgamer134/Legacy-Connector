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
import org.objectweb.asm.tree.TypeInsnNode;

/** A mod's own pack list and resource manager: made through the layer, which keeps the pack constructor and the missing namespace. */
class OwnPackListRowsTest implements Opcodes {
    private static final String LIST = "net/minecraft/server/packs/repository/PackRepository", MANAGER = "net/minecraft/server/packs/resources/FallbackResourceManager",
            MADE = "Lorg/kylebeep/legacyconnector/v1_19_2/migrate/PackConstructor1192;";

    @Test
    void theListOfTheOldVersions() {
        for (String source : List.of("1.13.2", "1.14.4", "1.15.2")) {
            assertEquals(List.of("Packs1152.newPackRepository(" + MADE + ")L" + LIST + ";"), made(source, LIST, "(" + MADE + ")V"), source);
        }
    }

    @Test
    void theManagerWithoutANamespace() {
        for (String source : List.of("1.13.2", "1.14.4")) {
            assertEquals(List.of("AllNamespaces1144.of(Lnet/minecraft/server/packs/PackType;)L" + MANAGER + ";"),
                    made(source, MANAGER, "(Lnet/minecraft/server/packs/PackType;)V"), source);
        }
    }

    private static List<String> made(String source, String type, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "f", "()V", null, null);
        m.instructions.add(new TypeInsnNode(NEW, type));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, type, "<init>", desc, false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 3;
        ClassNode node = new ClassNode();
        node.version = V1_8;
        node.access = ACC_PUBLIC;
        node.name = "mod/Packs";
        node.superName = "java/lang/Object";
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource(source));
        return Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> (MethodInsnNode) i)
                .map(i -> i.owner.replaceAll(".*/", "") + "." + i.name + i.desc).toList();
    }
}
