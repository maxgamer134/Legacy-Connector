package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.tree.MethodInsnNode;

/** Put into the game's own {@code ChunkMap}: the step that lets go of a chunk tells of an unfinished one behind the unload event of a finished one and before the save. */
class ChunkMapUnfinishedUnloadMixinTest {
    @Test
    void itIsToldBeforeTheSave(@TempDir Path dir) throws Exception {
        var map = PutBackHooks1165MixinTest.applied(dir, "ChunkMapUnfinishedUnloadMixin", "net.minecraft.server.level.ChunkMap");
        List<String> step = new ArrayList<>(), told = new ArrayList<>();
        for (var method : map.methods) {
            boolean order = method.name.startsWith("lambda$scheduleUnload$"), ours = method.name.contains("leftUnfinished");
            if (!order && !ours) continue;
            for (var insn : method.instructions) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (order && (call.name.equals("setLoaded") || call.name.contains("leftUnfinished") || call.name.equals("save"))) step.add(call.name.contains("leftUnfinished") ? "told" : call.name);
                if (ours && (call.name.equals("left") || call.name.equals("call"))) told.add(call.name);
            }
        }
        assertEquals(List.of("setLoaded", "told"), step);
        assertEquals(List.of("left", "call"), told);
    }
}
