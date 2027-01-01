package org.kylebeep.legacyconnector.mixin.embeddium;

import net.minecraft.client.Minecraft;
import org.kylebeep.legacyconnector.compat.DistanceSliders;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * PACK COMPAT (Embeddium 1.0, checked against 1.0.15; mod id "embeddium"; not legacy code): {@code SodiumDistanceRangeMixin} for the simulation
 * distance, whose slider ends at a fixed 32 ({@code general()}'s fourth lambda builds it). The render distance slider follows the game by itself.
 */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.gui.EmbeddiumGameOptionPages", remap = false)
public abstract class EmbeddiumDistanceRangeMixin {
    @ModifyConstant(method = "lambda$general$3", constant = @Constant(intValue = 32), remap = false, require = 0)
    private static int legacyconnector$simulationDistanceEnd(int max) {
        return DistanceSliders.end(Minecraft.getInstance().options.simulationDistance(), max);
    }
}
