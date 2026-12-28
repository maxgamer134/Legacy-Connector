package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.ItemBasedSteering;
import net.minecraft.world.entity.animal.pig.Pig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The pig's saddle, which mods up to 1.15 also took off ({@code setSaddle(false)}). */
@Mixin(Pig.class)
public interface PigSteeringAccess {
    @Accessor("steering")
    ItemBasedSteering legacyconnector$steering();
}
