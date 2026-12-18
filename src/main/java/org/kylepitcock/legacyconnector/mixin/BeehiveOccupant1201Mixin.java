package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.Beehive1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.21.1's bee occupant runs its tag cleanup and release through the put-back 1.20.1 methods ({@link Beehive1201}, {@code LegacyBeehiveMethodsMixin}). */
@Mixin(BeehiveBlockEntity.Occupant.class)
public abstract class BeehiveOccupant1201Mixin {
    @WrapOperation(method = "of", at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V"))
    private static void legacyconnector$ignoredTagsOnEnter(List<String> tags, Consumer<String> action, Operation<Void> original, @Local CompoundTag tag) {
        Beehive1201.removeIgnoredBeeTags(tag, tags);
    }

    @WrapOperation(method = "createEntity", at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V"))
    private void legacyconnector$ignoredTagsOnLeave(List<String> tags, Consumer<String> action, Operation<Void> original, @Local CompoundTag tag) {
        Beehive1201.removeIgnoredBeeTags(tag, tags);
    }

    @Inject(method = "setBeeReleaseData", at = @At("HEAD"))
    private static void legacyconnector$release(int ticksInHive, Bee bee, CallbackInfo ci) {
        Beehive1201.setBeeReleaseData(ticksInHive, bee);
    }
}
