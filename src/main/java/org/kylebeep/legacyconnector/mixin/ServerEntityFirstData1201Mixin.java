package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.v1_20_1.migrate.FirstEntityData1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An old mod's entity is sent its first values once ({@link FirstEntityData1201}). */
@Mixin(ServerEntity.class)
public abstract class ServerEntityFirstData1201Mixin {
    @Shadow
    @Final
    private Entity entity;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void legacyconnector$firstValuesOnce(CallbackInfo ci) {
        FirstEntityData1201.taken(entity);
    }
}
