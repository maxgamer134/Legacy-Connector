package org.kylepitcock.legacyconnector.mixin.compat;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.kylepitcock.legacyconnector.compat.tetra.TetraCloaks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PACK COMPAT (Tetra workbench and holosphere stats, generated materials; see {@link TetraCloaks}). A preview built with a material
 * whose item is still cloaked (Databank: Pastel's gemstones before their advancement) shows the current item's stats instead of the
 * preview's, every value obfuscated; an item that already holds a cloaked material shows its stats obfuscated. So neither screen reveals
 * what the cloak hides. Nothing changes for any other item, or without Databank.
 */
@Pseudo
@Mixin(targets = {"se.mickelus.tetra.blocks.workbench.gui.WorkbenchStatsGui",
        "se.mickelus.tetra.items.modular.impl.holo.gui.craft.HoloStatsGui"}, remap = false)
public abstract class TetraWorkbenchStatsCloakMixin {
    @Unique
    private static boolean legacyconnector$inner;

    @Shadow
    public abstract void update(ItemStack current, ItemStack preview, String slot, String improvement, Player player);

    @Inject(method = "update", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$cloakPreview(ItemStack current, ItemStack preview, String slot, String improvement, Player player, CallbackInfo ci) {
        if (legacyconnector$inner || preview == null || preview == current || !TetraCloaks.cloakedStack(preview)) return;
        ci.cancel();
        legacyconnector$inner = true;
        try {
            update(current, current, slot, improvement, player);
        } finally {
            legacyconnector$inner = false;
        }
        TetraCloaks.obfuscateStatValues(this);
    }

    @Inject(method = "update", at = @At("TAIL"), require = 0)
    private void legacyconnector$cloakCurrent(ItemStack current, ItemStack preview, String slot, String improvement, Player player, CallbackInfo ci) {
        if (legacyconnector$inner) return;
        if (TetraCloaks.cloakedStack(current) || (preview != current && TetraCloaks.cloakedStack(preview))) TetraCloaks.obfuscateStatValues(this);
    }
}
