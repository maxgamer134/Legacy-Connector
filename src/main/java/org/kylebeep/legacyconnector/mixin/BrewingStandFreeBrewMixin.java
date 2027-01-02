package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.FreeBrew;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** {@link FreeBrew}: the stand an old mod filled starts its brew without fuel. A stand no such mod filled ticks and saves as the game's. */
@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingStandFreeBrewMixin implements FreeBrew.Stand {
    @Unique
    private static final String LEGACYCONNECTOR$KEY = "LegacyConnectorFreeBrew";

    @Shadow
    private NonNullList<ItemStack> items;
    @Shadow
    int brewTime;
    @Shadow
    int fuel;
    @Shadow
    private Item ingredient;

    @Shadow
    private static boolean isBrewable(PotionBrewing brewing, NonNullList<ItemStack> items) {
        throw new AssertionError();
    }

    @Unique
    private NonNullList<ItemStack> legacyconnector$filled;

    @Override
    public void legacyconnector$fed() {
        legacyconnector$filled = FreeBrew.snapshot(items);
        ((BrewingStandBlockEntity) (Object) this).setChanged();
    }

    @Inject(method = "serverTick", at = @At("HEAD"))
    private static void legacyconnector$freeBrew(Level level, BlockPos pos, BlockState state, BrewingStandBlockEntity stand, CallbackInfo ci) {
        BrewingStandFreeBrewMixin self = (BrewingStandFreeBrewMixin) (Object) stand;
        if (self.legacyconnector$filled == null || !FreeBrew.starts(self.legacyconnector$filled, self.items, self.brewTime, self.fuel)
                || !isBrewable(level.potionBrewing(), self.items)) return;
        self.legacyconnector$filled = null;
        self.brewTime = 400;
        self.ingredient = self.items.get(3).getItem();
        stand.setChanged();
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void legacyconnector$saveFilled(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        if (legacyconnector$filled != null) tag.put(LEGACYCONNECTOR$KEY, ContainerHelper.saveAllItems(new CompoundTag(), legacyconnector$filled, registries));
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void legacyconnector$loadFilled(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        legacyconnector$filled = null;
        if (!tag.contains(LEGACYCONNECTOR$KEY, Tag.TAG_COMPOUND)) return;
        legacyconnector$filled = NonNullList.withSize(FreeBrew.SLOTS, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag.getCompound(LEGACYCONNECTOR$KEY), legacyconnector$filled, registries);
    }
}
