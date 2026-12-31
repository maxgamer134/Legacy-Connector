package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import org.kylebeep.legacyconnector.core.BrokenOnClient;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The client's level remembers which breaks of held items legacy code has shown already ({@link BrokenOnClient}). */
@Mixin(ClientLevel.class)
public abstract class ClientLevelBrokenItemsMixin implements BrokenOnClient.OfLevel {
    @Shadow
    @Final
    private BlockStatePredictionHandler blockStatePredictionHandler;
    @Unique
    private BrokenOnClient legacyconnector$brokenItems;

    @Override
    public BrokenOnClient legacyconnector$broken() {
        if (legacyconnector$brokenItems == null) legacyconnector$brokenItems = new BrokenOnClient();
        return legacyconnector$brokenItems;
    }

    @Override
    public int legacyconnector$action() {
        return blockStatePredictionHandler.currentSequence();
    }

    @Inject(method = "handleBlockChangedAck", at = @At("HEAD"), require = 0)
    private void legacyconnector$actionsDone(int sequence, CallbackInfo ci) {
        if (legacyconnector$brokenItems != null) legacyconnector$brokenItems.done(sequence);
    }
}
