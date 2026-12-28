package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.advancements.criterion.MinMaxBounds;
import net.minecraft.advancements.criterion.SlimePredicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_12_2.entity.SlimeSizes1122;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The size a loot table asks of a slime, asked of a 1.12.2 mod's slime too ({@link SlimeSizes1122}). The game's own slimes are answered as before. */
@Mixin(SlimePredicate.class)
public abstract class SlimePredicateHostMixin {
    @Shadow
    @Final
    private MinMaxBounds.Ints size;

    @ModifyReturnValue(method = "matches", at = @At("RETURN"))
    private boolean legacyconnector$hostedSlime(boolean matches, Entity entity, ServerLevel level, Vec3 position) {
        return matches || SlimeSizes1122.matches(size, entity);
    }
}
