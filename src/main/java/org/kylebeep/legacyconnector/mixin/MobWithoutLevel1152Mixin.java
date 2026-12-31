package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Supplier;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Entities1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A mob made for no level, as 1.15.2's constructor allowed ({@code level != null && level.getProfiler() != null ? ... : null}). */
@Mixin(Mob.class)
public abstract class MobWithoutLevel1152Mixin {
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getProfilerSupplier()Ljava/util/function/Supplier;"))
    private Supplier<ProfilerFiller> legacyconnector$noLevel(Level level, Operation<Supplier<ProfilerFiller>> original) {
        return Entities1192.goalProfiler(level, () -> original.call(level));
    }
}
