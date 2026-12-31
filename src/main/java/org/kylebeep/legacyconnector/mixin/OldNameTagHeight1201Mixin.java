package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.EntityAttachments;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_20_1.migrate.AskedOverrides1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.sugar.Local;

/** 1.20.1's renderer asked the entity's {@code getNameTagOffsetY()} for the height of the name; 1.21.1 reads an attachment of the entity type. */
@Mixin(EntityRenderer.class)
public abstract class OldNameTagHeight1201Mixin {
    @WrapOperation(method = "renderNameTag", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityAttachments;getNullable(Lnet/minecraft/world/entity/EntityAttachment;IF)Lnet/minecraft/world/phys/Vec3;"), require = 0)
    private Vec3 legacyconnector$ownHeight(EntityAttachments attachments, EntityAttachment kind, int index, float yaw, Operation<Vec3> original,
            @Local(argsOnly = true) Entity entity) {
        return AskedOverrides1201.nameTag(entity, original.call(attachments, kind, index, yaw));
    }
}
