package org.kylebeep.legacyconnector.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The chunks the game has dropped and not saved yet; the server thread's own. */
@Mixin(ChunkMap.class)
public interface ChunkMapDroppedChunksAccess {
    @Accessor("pendingUnloads")
    Long2ObjectLinkedOpenHashMap<ChunkHolder> legacyconnector$droppedChunks();
}
