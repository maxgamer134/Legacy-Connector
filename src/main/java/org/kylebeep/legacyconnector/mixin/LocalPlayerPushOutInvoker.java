package org.kylebeep.legacyconnector.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The local player's private push out of a block, for the legacy {@code EntityPlayerSP.pushOutOfBlocks}. */
@Mixin(net.minecraft.client.player.LocalPlayer.class)
public interface LocalPlayerPushOutInvoker {
    @Invoker("moveTowardsClosestSpace")
    void legacyconnector$pushOut(double x, double z);
}
