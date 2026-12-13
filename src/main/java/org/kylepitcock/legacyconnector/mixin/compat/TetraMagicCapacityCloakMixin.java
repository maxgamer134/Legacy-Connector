package org.kylepitcock.legacyconnector.mixin.compat;

import net.minecraft.world.item.ItemStack;
import org.kylepitcock.legacyconnector.compat.tetra.TetraCloaks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import com.llamalad7.mixinextras.sugar.Local;

/**
 * PACK COMPAT (Tetra workbench, generated materials; see {@link TetraCloaks}). The schematic's magic capacity preview of a material
 * whose item is still cloaked shows the current item's capacity, as the stat bars do ({@link TetraWorkbenchStatsCloakMixin}).
 */
@Pseudo
@Mixin(targets = "se.mickelus.tetra.blocks.workbench.gui.GuiSchematicDetail", remap = false)
public abstract class TetraMagicCapacityCloakMixin {
    @ModifyVariable(method = "updateMagicCapacity", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private ItemStack legacyconnector$cloakPreview(ItemStack preview, @Local(ordinal = 0, argsOnly = true) ItemStack current) {
        return preview != current && TetraCloaks.cloakedStack(preview) ? current : preview;
    }
}
