package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesMore1122.SPAWNER_ASKED}, {@code SPAWNER_ACTIVE}): 1.12.2 coremods decide in {@code MobSpawnerBaseLogic.isActivated} whether a mob
 * spawner works (a redstone switch, a longer range). A no-op without such a hook.
 */
@CoremodHook
@Mixin(BaseSpawner.class)
public abstract class BaseSpawnerActiveHook1122Mixin {
    /** The legacy view of a spawner in a minecart, made when a hook first asks. */
    @Unique
    private Object[] legacyconnector$cartView;

    @ModifyReturnValue(method = "isNearPlayer", at = @At("RETURN"), require = 0)
    private boolean legacyconnector$coremodActive(boolean near, Level level, BlockPos pos) {
        if (!CoremodSitesMore1122.spawnerHooked()) return near;
        if (legacyconnector$cartView == null) legacyconnector$cartView = new Object[1];
        return CoremodSitesMore1122.spawnerActive((BaseSpawner) (Object) this, legacyconnector$cartView, level, pos, near);
    }
}
