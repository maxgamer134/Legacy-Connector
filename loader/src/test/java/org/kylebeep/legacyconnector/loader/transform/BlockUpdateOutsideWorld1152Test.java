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

/**
 * Up to 1.15.2 a chunk noted a changed block at any height; from 1.16.5 on the game threw outside the world. The calls of the older mods go through the
 * layer, which tells the chunk nothing there; the newer mods' calls stay as they are.
 */
class BlockUpdateOutsideWorld1152Test {
    private static final String MC = "net/minecraft/", POS = "L" + MC + "core/BlockPos;", STATE = "L" + MC + "world/level/block/state/BlockState;";

    private static List<String> call(String source, String owner, String name, String desc) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "f", "()V", null, null);
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, owner, name, desc, false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/Own";
        node.superName = "java/lang/Object";
        m.maxStack = 12;
        m.maxLocals = 12;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource(source));
        return Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> {
            MethodInsnNode c = (MethodInsnNode) i;
            return c.owner.replaceAll(".*/", "") + "." + c.name;
        }).toList();
    }

    @Test
    void olderModsAskTheLayer() {
        String update = "(" + POS + STATE + STATE + "I)V";
        for (String source : List.of("1.13.2", "1.14.4", "1.15.2")) {
            for (String owner : List.of("world/level/Level", "server/level/ServerLevel", "client/multiplayer/ClientLevel")) {
                assertEquals(List.of("Misc1152.sendBlockUpdated"), call(source, MC + owner, "sendBlockUpdated", update), source + " " + owner);
            }
            assertEquals(List.of("Misc1152.blockChanged"), call(source, MC + "server/level/ServerChunkCache", "blockChanged", "(" + POS + ")V"), source);
        }
        assertEquals(List.of("Level.sendBlockUpdated"), call("1.16.5", MC + "world/level/Level", "sendBlockUpdated", update));
        assertEquals(List.of("ServerChunkCache.blockChanged"), call("1.16.5", MC + "server/level/ServerChunkCache", "blockChanged", "(" + POS + ")V"));
    }
}
