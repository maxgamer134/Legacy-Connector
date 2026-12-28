package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CallGaps1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.20.1's private {@code ServerPlayer.fudgeSpawnLocation(level)}, the last call of the constructor: it searched a free spot near the world spawn and moved
 * the player there. 1.21.1's constructor does both itself ({@code moveTo(adjustSpawnLocation(...))}). The method is back for mods that hook it or the call
 * (a mod that spares fake players the search); only then the constructor goes through it, once, and a player whose call a mod skipped stays where the
 * {@code Player} constructor put it, turned as it was. Applied before mods' mixins.
 */
@Mixin(value = ServerPlayer.class, priority = 100)
public abstract class ServerPlayerFudgeSpawnLegacy1201Mixin implements CallGaps1201.SpawnFudge {
    /** Set while the constructor's search runs: 1.21.1's own call, with what native mods wrapped around it. */
    @Unique
    private Operation<BlockPos> lc$search;

    @Unique
    private boolean lc$constructing;

    @Override
    public void fudgeSpawnLocation(ServerLevel level) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        BlockPos spawn = level.getRespawnData().pos();
        BlockPos spot = this.lc$search != null ? this.lc$search.call(self, level, spawn) : self.adjustSpawnLocation(level, spawn);
        self.snapTo(spot.getBottomCenter(), 0.0F, 0.0F);
    }

    @Unique
    public void lc$constructSpawn(ServerLevel level) {
        this.fudgeSpawnLocation(level);
    }

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;adjustSpawnLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/BlockPos;"))
    private BlockPos lc$askFudge(ServerPlayer self, ServerLevel level, BlockPos pos, Operation<BlockPos> original) {
        String owner = "net/minecraft/server/level/ServerPlayer", desc = "(Lnet/minecraft/server/level/ServerLevel;)V";
        if (!LegacyHookTargets.hooked(owner, "lc$constructSpawn", desc) && !LegacyHookTargets.hooked(owner, "fudgeSpawnLocation", desc)) {
            return original.call(self, level, pos);
        }
        this.lc$constructing = true;
        this.lc$search = original;
        try {
            this.lc$constructSpawn(level);
        } finally {
            this.lc$search = null;
        }
        return pos;
    }

    /** The put-back method has moved the player, or a mod kept it from doing so. */
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;moveTo(Lnet/minecraft/world/phys/Vec3;FF)V"))
    private void lc$movedAlready(ServerPlayer self, Vec3 spot, float yaw, float pitch, Operation<Void> original) {
        if (this.lc$constructing) this.lc$constructing = false;
        else original.call(self, spot, yaw, pitch);
    }
}
