package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import org.kylebeep.legacyconnector.v1_20_1.client.FailedBlockData1201;
import org.spongepowered.asm.mixin.Mixin;

/** A hosted mod's block entity that throws on its data packet is logged, and the player plays on ({@link FailedBlockData1201}). */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerFailedBlockData1201Mixin {
    @WrapMethod(method = "handleBlockEntityData")
    private void legacyconnector$failedData(ClientboundBlockEntityDataPacket packet, Operation<Void> handle) {
        FailedBlockData1201.handle(packet, () -> handle.call(packet));
    }
}
