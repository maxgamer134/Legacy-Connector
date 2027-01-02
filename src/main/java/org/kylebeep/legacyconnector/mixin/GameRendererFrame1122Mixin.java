package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.kylebeep.legacyconnector.v1_12_2.client.ClientEvents1122;
import org.kylebeep.legacyconnector.v1_12_2.client.RendererOverrides1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A 1.12.2 mod's subclass in {@code Minecraft.entityRenderer} has its overrides run around the modern steps ({@link RendererOverrides1122}). */
@Mixin(GameRenderer.class)
public abstract class GameRendererFrame1122Mixin {
    @WrapMethod(method = "render", require = 0)
    private void legacyconnector$frame1122(DeltaTracker deltaTracker, boolean renderLevel, Operation<Void> original) {
        RendererOverrides1122.frame(deltaTracker.getGameTimeDeltaPartialTick(false), System.nanoTime(), () -> original.call(deltaTracker, renderLevel));
    }

    @WrapMethod(method = "renderLevel", require = 0)
    private void legacyconnector$world1122(DeltaTracker deltaTracker, Operation<Void> original) {
        RendererOverrides1122.world(deltaTracker.getGameTimeDeltaPartialTick(true), System.nanoTime(), () -> original.call(deltaTracker));
    }

    @WrapMethod(method = "pick(F)V", require = 0)
    private void legacyconnector$pick1122(float partialTick, Operation<Void> original) {
        RendererOverrides1122.pick(partialTick, () -> original.call(partialTick));
    }

    @Inject(method = "tick", at = @At("TAIL"), require = 0)
    private void legacyconnector$tick1122(CallbackInfo ci) {
        ClientEvents1122.tickRenderer();
    }
}
