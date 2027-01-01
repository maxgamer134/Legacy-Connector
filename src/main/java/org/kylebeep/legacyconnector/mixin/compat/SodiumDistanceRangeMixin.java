package org.kylebeep.legacyconnector.mixin.compat;

import net.minecraft.client.Minecraft;
import org.kylebeep.legacyconnector.compat.DistanceSliders;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * PACK COMPAT (Sodium 0.8, mod id "sodium"; not legacy code): Sodium's settings offer a render and a simulation distance up to 32, and opening them puts a
 * larger stored value back to 12. A mod that widens the game's two options changed the same number in the settings screen of the Sodium of its time, a
 * class that is gone. The two sliders end where the game's options do, when that is above 32. Does nothing without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.SodiumConfigBuilder", remap = false)
public abstract class SodiumDistanceRangeMixin {
    @ModifyArg(method = "buildGeneralPage", remap = false, require = 0, index = 1,
            slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=sodium:general.render_distance")),
            at = @At(value = "INVOKE", ordinal = 0, remap = false,
                    target = "Lnet/caffeinemc/mods/sodium/api/config/structure/IntegerOptionBuilder;setRange(III)Lnet/caffeinemc/mods/sodium/api/config/structure/IntegerOptionBuilder;"))
    private int legacyconnector$renderDistanceEnd(int max) {
        return DistanceSliders.end(Minecraft.getInstance().options.renderDistance(), max);
    }

    @ModifyArg(method = "buildGeneralPage", remap = false, require = 0, index = 1,
            slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=sodium:general.simulation_distance")),
            at = @At(value = "INVOKE", ordinal = 0, remap = false,
                    target = "Lnet/caffeinemc/mods/sodium/api/config/structure/IntegerOptionBuilder;setRange(III)Lnet/caffeinemc/mods/sodium/api/config/structure/IntegerOptionBuilder;"))
    private int legacyconnector$simulationDistanceEnd(int max) {
        return DistanceSliders.end(Minecraft.getInstance().options.simulationDistance(), max);
    }
}
