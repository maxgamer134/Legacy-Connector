package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CrossbowShot1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.14 to 1.20.1's flag of an arrow shot from a crossbow, saved under its old name and gone once the arrow sticks in a block ({@link CrossbowShot1201}). */
@Mixin(AbstractArrow.class)
public abstract class ShotFromCrossbowLegacy1201Mixin extends Entity implements CrossbowShot1201.Arrow {
    @Shadow
    @Final
    private static EntityDataAccessor<Byte> ID_FLAGS;

    private ShotFromCrossbowLegacy1201Mixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Shadow
    private void setFlag(int flag, boolean on) {
        throw new AssertionError();
    }

    @Override
    public void lc$setShotFromCrossbow(boolean shot) {
        this.setFlag(CrossbowShot1201.TOLD, true);
        this.setFlag(CrossbowShot1201.SHOT, shot);
    }

    @ModifyReturnValue(method = "shotFromCrossbow", at = @At("RETURN"))
    private boolean legacyconnector$told(boolean modern) {
        return CrossbowShot1201.answer(this.entityData.get(ID_FLAGS), modern);
    }

    @Inject(method = "onHitBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/arrow/AbstractArrow;resetPiercedEntities()V"))
    private void legacyconnector$sticks(BlockHitResult hit, CallbackInfo ci) {
        if (legacyconnector$isTold()) this.setFlag(CrossbowShot1201.SHOT, false);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void legacyconnector$save(CompoundTag tag, CallbackInfo ci) {
        if (legacyconnector$isTold()) tag.putBoolean("ShotFromCrossbow", (this.entityData.get(ID_FLAGS) & CrossbowShot1201.SHOT) != 0);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void legacyconnector$load(CompoundTag tag, CallbackInfo ci) {
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "ShotFromCrossbow", 99)) lc$setShotFromCrossbow(tag.getBooleanOr("ShotFromCrossbow", false));
    }

    @Unique
    private boolean legacyconnector$isTold() {
        return (this.entityData.get(ID_FLAGS) & CrossbowShot1201.TOLD) != 0;
    }
}
