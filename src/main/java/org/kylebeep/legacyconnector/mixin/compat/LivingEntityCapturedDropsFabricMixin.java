package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import java.util.ArrayList;
import java.util.Collection;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import org.kylebeep.legacyconnector.mixinplugin.OnlyWithMod;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Porting Lib starts a capture of a dying mob's drops at the head of {@code dropAllDeathLoot} and reads it at the return. NeoForge now captures inside that
 * method itself, under the same method names, and has ended the capture before the return: every death threw on a null list. When a hook at the head has
 * started a capture, the game's drop event still runs, and the drops it lets through are left captured for the hook at the return, which drops them.
 */
@OnlyWithMod({"porting_lib", "porting_lib_base", "porting_lib_entity"})
@Mixin(value = LivingEntity.class, priority = 1500)
public abstract class LivingEntityCapturedDropsFabricMixin {
    @WrapOperation(method = "dropAllDeathLoot", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;captureDrops(Ljava/util/Collection;)Ljava/util/Collection;", ordinal = 0))
    private Collection<ItemEntity> legacyconnector$outerCapture(LivingEntity self, Collection<ItemEntity> list, Operation<Collection<ItemEntity>> original,
            @Share("outerCapture") LocalBooleanRef outer) {
        outer.set(self.captureDrops() != null);
        return original.call(self, list);
    }

    @WrapOperation(method = "dropAllDeathLoot", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/common/CommonHooks;onLivingDrops(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;Ljava/util/Collection;Z)Z"))
    private boolean legacyconnector$leaveCaptured(LivingEntity self, DamageSource source, Collection<ItemEntity> drops, boolean byPlayer,
            Operation<Boolean> original, @Share("outerCapture") LocalBooleanRef outer) {
        boolean cancelled = original.call(self, source, drops, byPlayer);
        if (!outer.get()) return cancelled;
        self.captureDrops(cancelled ? new ArrayList<>() : drops);
        return true;
    }

    /** Runs after the hooks at the return (this mixin's priority): drops none of them took are not lost. */
    @Inject(method = "dropAllDeathLoot", at = @At("RETURN"), require = 0)
    private void legacyconnector$dropLeftCaptured(CallbackInfo ci, @Share("outerCapture") LocalBooleanRef outer) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!outer.get()) return;
        Collection<ItemEntity> left = self.captureDrops(null);
        if (left != null) left.forEach(item -> self.level().addFreshEntity(item));
    }
}
