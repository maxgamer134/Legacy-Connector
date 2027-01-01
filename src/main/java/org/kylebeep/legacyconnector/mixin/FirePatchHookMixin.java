package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.RandomPatchFeature;
import net.minecraft.world.level.levelgen.feature.configurations.RandomPatchConfiguration;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Coremod hook sites (generic, {@code CoremodSitesGen.FIRE_PATCH_START/FIRE_PATCH_END}): 1.7.10 made the fire of the Nether's terrain in
 * {@code WorldGenFire.generate}; the modern game does it with a random patch of fire. A no-op without such a hook.
 */
@CoremodHook
@Mixin(RandomPatchFeature.class)
public abstract class FirePatchHookMixin {
    @WrapMethod(method = "place", require = 0)
    private boolean legacyconnector$coremodFirePatch(FeaturePlaceContext<RandomPatchConfiguration> context, Operation<Boolean> original) {
        if (!CoremodSitesGen.firePatchListed() || !CoremodSitesGen.isFirePatch(context.config())) return original.call(context);
        return CoremodSitesGen.firePatch(context.level(), context.origin(), () -> original.call(context));
    }
}
