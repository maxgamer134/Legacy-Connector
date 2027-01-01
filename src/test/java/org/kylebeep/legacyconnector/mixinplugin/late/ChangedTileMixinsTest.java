package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** What the game's level does after a change of a block entity asks the layer before it takes a chunk; the pretend level of the other tests does the same by hand. */
class ChangedTileMixinsTest {
    /** Their names in the game's class have more before and behind. */
    private static final List<String> HOOKS = List.of("changedOnItsWayOut", "notYetLoaded", "withWhatWasWritten");

    private static List<String> calls(ClassNode level, String method) {
        List<String> out = new ArrayList<>();
        for (var m : level.methods) {
            if (!m.name.equals(method) && !m.name.endsWith("$" + method)) continue;
            for (var insn : m.instructions) if (insn instanceof MethodInsnNode call) out.add(HOOKS.stream().filter(call.name::contains).findFirst().orElse(call.name));
        }
        return out;
    }

    @Test
    void theMarkAsksFirst(@TempDir Path dir) throws Exception {
        var level = PutBackHooks1165MixinTest.applied(dir, "LevelChangedTileMixin", "net.minecraft.world.level.Level");
        assertEquals(List.of("hasChunkAt", "changedOnItsWayOut", "getChunkAt", "setUnsaved"), calls(level, "blockEntityChanged"));
        assertEquals(List.of("there"), calls(level, "changedOnItsWayOut"));
    }

    @Test
    void theSaveAsksFirst(@TempDir Path dir) throws Exception {
        var map = PutBackHooks1165MixinTest.applied(dir, "ChunkMapLateWritesMixin", "net.minecraft.server.level.ChunkMap");
        var step = calls(map, "save");
        assertEquals("withWhatWasWritten", step.get(0), step.toString());
        assertEquals(List.of("toSave"), calls(map, "withWhatWasWritten"));
    }

    @Test
    void theComparatorsAreReadThroughTheRule(@TempDir Path dir) throws Exception {
        var level = PutBackHooks1165MixinTest.applied(dir, "mixinextras.OutputSignalEdgeMixin", "net.minecraft.world.level.Level");
        var step = calls(level, "updateNeighbourForOutputSignal");
        assertEquals(2, step.stream().filter("notYetLoaded"::equals).count(), step.toString());
        assertEquals(0, step.stream().filter("getBlockState"::equals).count(), step.toString());
        assertEquals("waits", calls(level, "notYetLoaded").stream().filter(c -> c.equals("waits") || c.equals("putOff") || c.equals("call")).findFirst().orElse(""));
    }
}
