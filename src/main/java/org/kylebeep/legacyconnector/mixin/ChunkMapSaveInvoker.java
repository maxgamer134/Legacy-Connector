package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Saves one chunk as the game does. */
@Mixin(ChunkMap.class)
public interface ChunkMapSaveInvoker {
    @Invoker("save")
    boolean legacyconnector$save(ChunkAccess chunk);
}
