package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEnds1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Coremod hook site {@code CoremodSitesEnds1710.ENTITIES_BUT_ONE}: the answer of {@code World.getEntitiesWithinAABBExcludingEntity}. A no-op without such a hook. */
@CoremodHook
@Mixin(Level.class)
public abstract class LevelEntitySearchHook1710Mixin {
    @ModifyReturnValue(method = "getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;", at = @At("RETURN"), require = 0)
    private List<Entity> legacyconnector$coremodEntities(List<Entity> found, @Local(argsOnly = true) Entity except, @Local(argsOnly = true) AABB box,
            @Local(argsOnly = true) Predicate<? super Entity> wanted) {
        return CoremodSitesEnds1710.ENTITIES_BUT_ONE.listed() ? CoremodSitesEnds1710.found((Level) (Object) this, except, box, wanted, found) : found;
    }
}
