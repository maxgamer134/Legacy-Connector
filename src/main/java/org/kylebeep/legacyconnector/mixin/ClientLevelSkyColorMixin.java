package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * MOD-SPECIFIC COMPAT (DragonAPI): the sky colour goes through DragonAPI's SkyColorEvent, which its coremod posted from
 * {@code ForgeHooksClient.getSkyBlendColour} (VoidMonster darkens the sky with the fog). See
 * {@code compat.dragonapi.DragonApiClientEvents}; a no-op without DragonAPI.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelSkyColorMixin {
    // around the whole method: a mod that answers it early from a cache (a performance mod does) returns before a hook at RETURN
    @WrapMethod(method = "getSkyColor")
    private Vec3 legacyconnector$dragonApiSkyColor(Vec3 pos, float partialTick, Operation<Vec3> original) {
        Vec3 color = original.call(pos, partialTick);
        // a mod dimension's legacy provider that overrides getSkyColor decides the sky colour
        Vec3 fromProvider = org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects.skyColor((ClientLevel) (Object) this, color, partialTick);
        if (fromProvider != color) return fromProvider;
        fromProvider = org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122.skyColor((ClientLevel) (Object) this, color, partialTick);
        if (fromProvider != color) return fromProvider;
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.SKY_COLOR_HOOK.listed()) {
            Vec3 hooked = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.colorHook(
                    org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.SKY_COLOR_HOOK, (ClientLevel) (Object) this);
            if (hooked != null) return hooked;
        }
        return org.kylebeep.legacyconnector.v1_7_10.compat.dragonapi.DragonApiClientEvents.skyColor(color);
    }

    // 1.7.10's drawClouds and 1.12.2's getCloudColor of a mod dimension's provider
    @WrapMethod(method = "getCloudColor")
    private Vec3 legacyconnector$providerCloudColor(float partialTick, Operation<Vec3> original) {
        Vec3 color = original.call(partialTick);
        Vec3 fromProvider = org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects.cloudColor((ClientLevel) (Object) this, color, partialTick);
        if (fromProvider != color) return fromProvider;
        return org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122.cloudColor((ClientLevel) (Object) this, color, partialTick);
    }

    @Inject(method = "getSkyDarken(F)F", at = @At("RETURN"), cancellable = true)
    private void legacyconnector$providerSunBrightness(float partialTick, CallbackInfoReturnable<Float> cir) {
        float current = cir.getReturnValue();
        float out = org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects.sunBrightness((ClientLevel) (Object) this, current, partialTick);
        if (out == current) out = org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122.sunBrightness((ClientLevel) (Object) this, current, partialTick);
        if (out != current) cir.setReturnValue(out);
    }

    @Inject(method = "getStarBrightness", at = @At("RETURN"), cancellable = true)
    private void legacyconnector$providerStarBrightness(float partialTick, CallbackInfoReturnable<Float> cir) {
        float current = cir.getReturnValue();
        float out = org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects.starBrightness((ClientLevel) (Object) this, current, partialTick);
        if (out == current) out = org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122.starBrightness((ClientLevel) (Object) this, current, partialTick);
        if (out != current) cir.setReturnValue(out);
    }
}
