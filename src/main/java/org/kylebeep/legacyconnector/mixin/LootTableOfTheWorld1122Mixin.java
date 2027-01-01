package org.kylebeep.legacyconnector.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.world.level.storage.loot.LootTable;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldLoot1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** With mods of 1.12.2, a loot table in the world's own {@code data/loot_tables} folder comes before the game's and the mods', see {@link WorldLoot1122}. */
@Mixin(ReloadableServerRegistries.Holder.class)
public abstract class LootTableOfTheWorld1122Mixin {
    @Inject(method = "getLootTable", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$worldsOwn(ResourceKey<LootTable> key, CallbackInfoReturnable<LootTable> cir) {
        LootTable own = WorldLoot1122.table((ReloadableServerRegistries.Holder) (Object) this, key);
        if (own != null) cir.setReturnValue(own);
    }
}
