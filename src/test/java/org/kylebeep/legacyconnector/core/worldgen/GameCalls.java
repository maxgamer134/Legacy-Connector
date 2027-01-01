package org.kylebeep.legacyconnector.core.worldgen;

import java.io.IOException;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Counts the calls in a class of the game, for tests of what a mixin hooks. */
public final class GameCalls {
    private GameCalls() {}

    public static int in(String type, String method, String owner, String called) throws IOException {
        var node = new ClassNode();
        try (var in = GameCalls.class.getClassLoader().getResourceAsStream(type + ".class")) {
            new ClassReader(in).accept(node, 0);
        }
        int found = 0;
        for (var m : node.methods) {
            if (!m.name.equals(method)) continue;
            for (var i : m.instructions) if (i instanceof MethodInsnNode call && call.owner.equals(owner) && call.name.equals(called)) found++;
        }
        return found;
    }
}
