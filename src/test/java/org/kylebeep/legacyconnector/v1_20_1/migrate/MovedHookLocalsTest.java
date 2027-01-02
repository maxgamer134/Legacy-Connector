package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SimpleVerifier;

/**
 * Architectury's chunk save and cat spawn hooks move to calls 1.21.1 re-signed and capture the locals there: a capture that no longer fits is skipped
 * without a word, so what the game's method holds at the call must be what the handler names.
 */
class MovedHookLocalsTest {
    /** The types of the locals after the parameters, in slot order, where {@code method} first calls {@code call}. */
    private static List<String> locals(String owner, String method, String call) throws IOException, AnalyzerException {
        ClassNode node = new ClassNode();
        try (InputStream in = MovedHookLocalsTest.class.getClassLoader().getResourceAsStream(owner + ".class")) {
            new ClassReader(in).accept(node, 0);
        }
        MethodNode m = node.methods.stream().filter(x -> x.name.equals(method)).findFirst().orElseThrow();
        SimpleVerifier types = new SimpleVerifier(Type.getObjectType(node.name), Type.getObjectType(node.superName), false);
        types.setClassLoader(MovedHookLocalsTest.class.getClassLoader());
        Frame<BasicValue>[] frames = new Analyzer<>(types).analyze(node.name, m);
        int params = (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (Type t : Type.getArgumentTypes(m.desc)) params += t.getSize();
        for (int i = 0; i < m.instructions.size(); i++) {
            if (!(m.instructions.get(i) instanceof MethodInsnNode made) || !(made.name + made.desc).startsWith(call)) continue;
            List<String> out = new ArrayList<>();
            for (int slot = params; slot < frames[i].getLocals(); slot++) {
                Type t = frames[i].getLocal(slot).getType();
                if (t != null) out.add(t.getSort() == Type.OBJECT ? t.getInternalName() : t.getDescriptor());
            }
            return out;
        }
        throw new AssertionError(method + " does not call " + call);
    }

    @Test
    void theChunkSaveHookStillGetsPositionStatusAndTag() throws Exception {
        assertEquals(List.of("net/minecraft/world/level/ChunkPos", "net/minecraft/world/level/chunk/status/ChunkStatus", "net/minecraft/nbt/CompoundTag"),
                locals("net/minecraft/server/level/ChunkMap", "save", "write(Lnet/minecraft/world/level/ChunkPos;").subList(0, 3));
    }

    @Test
    void theCatSpawnHookStillGetsTheCat() throws Exception {
        assertEquals("net/minecraft/world/entity/animal/Cat", locals("net/minecraft/world/entity/npc/CatSpawner", "spawnCat", "finalizeSpawn").get(0));
    }
}
