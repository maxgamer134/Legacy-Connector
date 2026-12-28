package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.dimension.end.EnderDragonFight;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DragonFightNbt1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyNbtHooks1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The dragon fight's constructor of 1.16 to 1.19.4, {@code EndDragonFight(level, seed, tag)}, put back as a method so legacy injections into it still
 * have a target ({@code K} row of {@code forward/1.20.1/mixin-targets.tsv}); applied before mods' mixins (priority). Called when a fight was made.
 */
@Mixin(value = EnderDragonFight.class, priority = 100)
public abstract class EndDragonFightLegacy1201Mixin implements LegacyNbtHooks1201.FightLoaded {
    @Override
    public void lc$loaded(ServerLevel level, long seed, CompoundTag tag) {
    }

    @Inject(method = "<init>(Lnet/minecraft/server/level/ServerLevel;JLnet/minecraft/world/level/dimension/end/EndDragonFight$Data;Lnet/minecraft/core/BlockPos;)V",
            at = @At("RETURN"))
    private void legacyconnector$loaded(ServerLevel level, long seed, EnderDragonFight.Data data, BlockPos origin, CallbackInfo ci) {
        lc$loaded(level, seed, DragonFightNbt1201.toTag(data));
    }
}
