package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesViewer1122;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Coremod hook place where the tracker asks whether a player sees an entity ({@link CoremodSitesViewer1122#IN_SIGHT}); the chunk must have been sent, as in 1.12.2. No-ops without such hooks. */
@CoremodHook
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class TrackedViewerHook1122Mixin {
    @Final
    @Shadow
    Entity entity;

    @ModifyVariable(method = "updatePlayer", at = @At("STORE"), ordinal = 0, require = 0)
    private boolean legacyconnector$coremodInSight(boolean sees, ServerPlayer player, @Local(ordinal = 1) double distance, @Local(ordinal = 2) double range) {
        if (!CoremodSitesViewer1122.IN_SIGHT.listed()) return sees;
        return CoremodSitesViewer1122.inSight(entity, player, distance <= range && entity.broadcastToPlayer(player))
                && player.serverLevel().getChunkSource().chunkMap.isChunkTracked(player, entity.chunkPosition().x, entity.chunkPosition().z);
    }
}
