package org.kylebeep.legacyconnector.mixin;

import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The providers mods attach to this object live in it, and are freed with it (see {@link Caps1201.Holder1201}). */
@Mixin(ItemStack.class)
public abstract class ItemStackForgeCapsMixin implements Caps1201.Holder1201, ICapabilityProvider {
    @Unique
    private Object legacyconnector$caps;

    @Override
    public Object legacyconnector$caps() {
        return legacyconnector$caps;
    }

    @Override
    public void legacyconnector$caps(Object caps) {
        legacyconnector$caps = caps;
    }

    /** Forge serialized the stack's providers (capNBT) when it was copied or saved: their data goes into the stack's component first. */
    @Inject(method = {"copy", "transmuteCopy(Lnet/minecraft/world/level/ItemLike;I)Lnet/minecraft/world/item/ItemStack;", "save(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/nbt/Tag;",
            "save(Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/Tag;)Lnet/minecraft/nbt/Tag;"}, at = @At("HEAD"))
    private void legacyconnector$writeBackCaps(CallbackInfoReturnable<?> cir) {
        Caps1201.writeBack((ItemStack) (Object) this);
    }

    /** Forge compared the stacks' providers as they are now (see {@link Caps1201#sameStack}). */
    @Inject(method = "isSameItemSameComponents", at = @At("HEAD"), cancellable = true)
    private static void legacyconnector$compareCaps(ItemStack stack, ItemStack other, CallbackInfoReturnable<Boolean> cir) {
        if (!stack.is(other.getItem())) return;
        Boolean same = Caps1201.sameStack(stack, other);
        if (same != null) cir.setReturnValue(same);
    }

    /** Stacks that are the same have the same hash (see {@link Caps1201#hashWithoutCaps}). */
    @Inject(method = "hashItemAndComponents", at = @At("RETURN"), cancellable = true)
    private static void legacyconnector$hashWithoutCaps(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        Integer hash = Caps1201.hashWithoutCaps(stack);
        if (hash != null) cir.setReturnValue(hash);
    }

    /**
     * Forge 1.20.1's game objects were capability providers: this one is one again, answering through the layer (see {@link Caps1201#objectGetCapability}).
     * The form without a side stays the interface's, which asks this one: a class's own override answers it too.
     */
    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        return Caps1201.objectGetCapability(this, cap, side);
    }
}
