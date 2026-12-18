package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.function.Predicate;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.kylepitcock.legacyconnector.mixinplugin.CoremodHook;
import org.kylepitcock.legacyconnector.v1_12_2.client.CoremodSitesR8A1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook sites (generic) of 1.21's GameRenderer:
 * <ul>
 * <li>{@code CoremodSitesR8A1122.NAUSEA}: 1.12.2 coremods turned the camera after EntityRenderer.setupCameraTransform (nausea wobble, view bobbing);
 * renderLevel multiplies the view transform (hurt tilt, bobbing) into the projection here, so the hooks change that transform first.</li>
 * <li>{@code CoremodSitesR8A1122.PICK_RAY}: 1.12.2 coremods answered the start and end of the crosshair's entity ray in EntityRenderer.getMouseOver; pick
 * computes the end (Vec3.add) and searches entities along the ray (ProjectileUtil.getEntityHitResult).</li>
 * </ul>
 * A no-op without such hooks.
 */
@CoremodHook
@Mixin(GameRenderer.class)
public abstract class GameRendererHook1122r8AMixin {
    @Shadow private int confusionAnimationTick;

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;mul(Lorg/joml/Matrix4fc;)Lorg/joml/Matrix4f;", ordinal = 0),
            require = 0)
    private Matrix4f legacyconnector$coremodWorldPassCamera(Matrix4f projection, Matrix4fc view, Operation<Matrix4f> original,
            @Local(argsOnly = true) DeltaTracker deltaTracker) {
        if (CoremodSitesR8A1122.NAUSEA.listed() || CoremodSitesR8A1122.CAMERA_END.listed()) {
            Matrix4f changed = CoremodSitesR8A1122.worldPassTransform(view, deltaTracker.getGameTimeDeltaPartialTick(true), confusionAnimationTick);
            if (changed != null) return original.call(projection, changed);
        }
        return original.call(projection, view);
    }

    @WrapOperation(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"), require = 0)
    private Vec3 legacyconnector$coremodPickRayEnd(Vec3 eye, double x, double y, double z, Operation<Vec3> original,
            @Local(argsOnly = true, ordinal = 0) double blockRange, @Local(argsOnly = true, ordinal = 1) double entityRange) {
        Vec3 end = original.call(eye, x, y, z);
        return CoremodSitesR8A1122.PICK_RAY.listed() ? CoremodSitesR8A1122.pickEnd(end, Math.max(blockRange, entityRange)) : end;
    }

    @WrapOperation(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/ProjectileUtil;getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;"),
            require = 0)
    private EntityHitResult legacyconnector$coremodPickRayStart(Entity shooter, Vec3 start, Vec3 end, AABB box, Predicate<Entity> filter, double distanceSqr,
            Operation<EntityHitResult> original) {
        if (CoremodSitesR8A1122.PICK_RAY.listed()) {
            Vec3 from = CoremodSitesR8A1122.pickStart(start);
            if (from != start) {
                // the answered ray can leave the box vanilla built around the look ray
                return original.call(shooter, from, end, box.minmax(new AABB(from, end).inflate(1.0)), filter, distanceSqr);
            }
        }
        return original.call(shooter, start, end, box, filter, distanceSqr);
    }
}
