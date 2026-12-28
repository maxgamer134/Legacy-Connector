package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ForgeReach1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Whether a player may use a block or touch an entity there: Forge's patches asked {@code player.canReach} ({@link ForgeReach1201}). */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketReach1201Mixin {
    @Shadow
    public ServerPlayer player;

    @ModifyExpressionValue(method = "handleUseItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;canInteractWithBlock(Lnet/minecraft/core/BlockPos;D)Z"))
    private boolean legacyconnector$blockInReach(boolean near, @Local(argsOnly = true) ServerboundUseItemOnPacket packet) {
        return ForgeReach1201.blockInReach(player, packet.getHitResult().getBlockPos(), near);
    }

    @ModifyExpressionValue(method = "handleInteract", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;canInteractWithEntity(Lnet/minecraft/world/phys/AABB;D)Z"))
    private boolean legacyconnector$entityInReach(boolean near, @Local(argsOnly = true) ServerboundInteractPacket packet) {
        Entity entity = packet.getTarget(player.level());
        return entity == null ? near : ForgeReach1201.entityInReach(player, entity, near);
    }
}
