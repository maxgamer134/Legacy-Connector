package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.MethodInsnNode;

/** Put into the game's own chunks: every chunk holds its legacy objects, and the loaded one takes over those of the generated chunk it is made out of. */
class ChunkViewAnchorMixinsTest {
    @Test
    void everyChunkHoldsThem(@TempDir Path dir) throws Exception {
        var chunk = PutBackHooks1165MixinTest.applied(dir, "ChunkViewAnchorMixin", "net.minecraft.world.level.chunk.ChunkAccess");
        assertTrue(chunk.interfaces.contains("org/kylebeep/legacyconnector/core/ChunkViewAnchor"));
        List<String> made = new ArrayList<>();
        for (var method : chunk.methods) if (method.name.startsWith("mcc$") && (method.access & Opcodes.ACC_ABSTRACT) == 0) made.add(method.name + method.desc);
        for (String wanted : List.of("mcc$anchoredView(I)Lorg/kylebeep/legacyconnector/core/ChunkViewAnchor$View;", "mcc$anchorView(ILorg/kylebeep/legacyconnector/core/ChunkViewAnchor$View;)V",
                "mcc$loadedAs()Lnet/minecraft/world/level/chunk/ChunkAccess;", "mcc$loadedAs(Lnet/minecraft/world/level/chunk/ChunkAccess;)V")) assertTrue(made.contains(wanted), wanted + " in " + made);
    }

    @Test
    void theLoadedChunkTakesThemOverWhenItIsMade(@TempDir Path dir) throws Exception {
        var chunk = PutBackHooks1165MixinTest.applied(dir, "LevelChunkPromotedViewMixin", "net.minecraft.world.level.chunk.LevelChunk");
        List<String> makers = new ArrayList<>();
        for (var method : chunk.methods) {
            if (!method.name.equals("<init>")) continue;
            for (var insn : method.instructions) if (insn instanceof MethodInsnNode call && call.name.contains("legacyconnector$promoted")) makers.add(method.desc);
        }
        assertEquals(List.of("(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ProtoChunk;Lnet/minecraft/world/level/chunk/LevelChunk$PostLoadProcessor;)V"), makers);
    }
}
