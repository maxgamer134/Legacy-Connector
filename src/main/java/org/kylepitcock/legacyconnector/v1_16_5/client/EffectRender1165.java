package org.kylepitcock.legacyconnector.v1_16_5.client;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions;

/** Forge 36's {@code IForgeEffect.shouldRender}/{@code shouldRenderHUD}: NeoForge's client effect extensions answer them (forward stage A1). */
public final class EffectRender1165 {
    private EffectRender1165() {}

    /** {@code effect.shouldRender(instance)}: shown in the inventory's effect list. */
    public static boolean shouldRender(MobEffect effect, MobEffectInstance instance) {
        return IClientMobEffectExtensions.of(effect).isVisibleInInventory(instance);
    }

    /** {@code effect.shouldRenderHUD(instance)}: shown in the top-right HUD. */
    public static boolean shouldRenderHUD(MobEffect effect, MobEffectInstance instance) {
        return IClientMobEffectExtensions.of(effect).isVisibleInGui(instance);
    }
}
