package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.animal.bee.Bee;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The bee's count of crops grown since it last had pollen (ten at most). */
@Mixin(Bee.class)
public interface BeeCropsAccessor {
    @Invoker("incrementNumCropsGrownSincePollination")
    void legacyconnector$grewCrop();
}
