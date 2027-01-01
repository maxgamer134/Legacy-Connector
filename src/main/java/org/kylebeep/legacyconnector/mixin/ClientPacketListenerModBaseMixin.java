package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import org.kylebeep.legacyconnector.core.ModBaseValues;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** What an old mod set on the client's player only (the step height was a field of each side) goes with a respawn, too; a change of dimension keeps it as the server does. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerModBaseMixin {
    private static final String MAP = "Lnet/minecraft/world/entity/ai/attributes/AttributeMap;";

    @WrapOperation(method = "handleRespawn", at = {@At(value = "INVOKE", target = MAP + "assignBaseValues(" + MAP + ")V"),
            @At(value = "INVOKE", target = MAP + "assignAllValues(" + MAP + ")V")})
    private void legacyconnector$carryOver(AttributeMap fresh, AttributeMap gone, Operation<Void> original, @Local(argsOnly = true) ClientboundRespawnPacket packet) {
        if (packet.shouldKeep(ClientboundRespawnPacket.KEEP_ENTITY_DATA)) original.call(fresh, gone);
        else ModBaseValues.carryOver(fresh, gone, () -> original.call(fresh, gone));
    }
}
