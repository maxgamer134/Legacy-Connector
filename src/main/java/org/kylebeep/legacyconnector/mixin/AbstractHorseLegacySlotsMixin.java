package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.kylebeep.legacyconnector.v1_20_1.LegacyHorseSlots1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HorseInventory1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The inventory of a horse with the slots of 1.20.1, for mods' horses ({@link HorseInventory1201}). */
@Mixin(AbstractHorse.class)
public abstract class AbstractHorseLegacySlotsMixin implements LegacyHorseSlots1201 {
    @Shadow
    protected SimpleContainer inventory;

    @Unique
    private SimpleContainer lc$view;

    @Shadow
    public abstract int getInventorySize();

    @Shadow
    protected abstract void syncSaddleToClients();

    /** 1.20.1's {@code getInventorySize()}, which mods override (mc-overrides.tsv): one more than 1.21.1's for the armour. */
    public int lc$inventorySize() {
        return this.getInventorySize() + 1;
    }

    @ModifyExpressionValue(method = "createInventory", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/animal/horse/AbstractHorse;getInventorySize()I"), require = 0)
    private int legacyconnector$inventorySize(int size) {
        return Math.max(1, size + this.lc$inventorySize() - (this.getInventorySize() + 1));
    }

    @ModifyVariable(method = "hasInventoryChanged", at = @At("HEAD"), argsOnly = true, require = 0)
    private Container legacyconnector$sameInventory(Container container) {
        return HorseInventory1201.modern(container);
    }

    /**
     * The armour's slot number up to 1.20.1. The game has no use for it now (its commands say {@code armor.body}, 105); 400, 499 and 500 and up kept their
     * meaning. Here and not at the mods' calls, so that a mod horse's own {@code getSlot} and its super call answer as before.
     */
    @Inject(method = "getSlot", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$armourSlot(int slot, CallbackInfoReturnable<SlotAccess> cir) {
        if (slot == HorseInventory1201.ARMOUR_SLOT) cir.setReturnValue(HorseInventory1201.armourSlot((AbstractHorse) (Object) this));
    }

    @Override
    public void lc$updateContainerEquipment() {
        this.syncSaddleToClients();
    }

    @Override
    public SimpleContainer lc$modernInventory() {
        return this.inventory;
    }

    @Override
    public void lc$setModernInventory(SimpleContainer modern) {
        this.inventory = modern;
    }

    @Override
    public SimpleContainer lc$legacyInventory() {
        SimpleContainer modern = this.inventory;
        if (modern == null) return null;
        if (!HorseInventory1201.isViewOf(this.lc$view, modern)) this.lc$view = HorseInventory1201.view((AbstractHorse) (Object) this, modern);
        return this.lc$view;
    }

    @Override
    public int lc$legacyInventorySize() {
        return this.lc$inventorySize();
    }
}
