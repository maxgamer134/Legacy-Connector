package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.util.context.ContextKeySet;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyLootContextBuilder1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hooks of 1.18.2 and 1.19.2 mods in {@code LootContext.Builder.create} also see the loot the game itself rolls. */
@Mixin(LootParams.Builder.class)
public abstract class LootParamsLegacyCreateHooks1192Mixin {
    @Inject(method = "create", at = @At("HEAD"))
    private void legacyconnector$oldBuilderHooks(ContextKeySet set, CallbackInfoReturnable<LootParams> cir) {
        LegacyLootContextBuilder1192.vanillaCreates((LootParams.Builder) (Object) this, set);
    }
}
