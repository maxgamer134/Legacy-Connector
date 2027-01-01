package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.core.UnloadingChunk;
import org.spongepowered.asm.mixin.Mixin;

/** Hosted tile entities that hear that their chunk goes can still look at it ({@link UnloadingChunk#tiles}). */
@Mixin(ServerLevel.class)
public abstract class ServerLevelUnloadingTilesMixin {
    @WrapMethod(method = "unload", require = 0)
    private void legacyconnector$stillThere(LevelChunk chunk, Operation<Void> original) {
        UnloadingChunk.tiles((ServerLevel) (Object) this, chunk, () -> original.call(chunk));
    }
}
