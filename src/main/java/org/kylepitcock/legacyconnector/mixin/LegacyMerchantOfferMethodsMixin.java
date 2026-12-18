package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyNbtHooks1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Work points of 1.20.1's {@code MerchantOffer} that 1.21.1 dropped, put back so legacy injections into them still have a target ({@code E} and {@code K}
 * rows of {@code forward/1.20.1/mixin-targets.tsv}); applied before mods' mixins (priority). {@code isRequiredItem(given, cost)} decided each cost of
 * {@code satisfiedBy}: the 1.21.1 cost test goes through it (with the cost's own test as its answer). The NBT constructor and {@code createTag()} are called
 * where a villager reads and writes its offers ({@code Merchant1201}).
 */
@Mixin(value = MerchantOffer.class, priority = 100)
public abstract class LegacyMerchantOfferMethodsMixin implements LegacyNbtHooks1201.Loaded, LegacyNbtHooks1201.Saved {
    @Unique
    private ItemCost legacyconnector$cost;

    @Override
    public void lc$loaded(CompoundTag tag) {
    }

    @Override
    public CompoundTag createTag() {
        return new CompoundTag();
    }

    private boolean isRequiredItem(ItemStack given, ItemStack cost) {
        ItemCost c = this.legacyconnector$cost;
        return c != null ? c.test(given) : ItemStack.isSameItemSameComponents(given, cost);
    }

    @Redirect(method = "satisfiedBy", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/trading/ItemCost;test(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean legacyconnector$requiredItem(ItemCost cost, ItemStack given) {
        ItemCost before = this.legacyconnector$cost;
        this.legacyconnector$cost = cost;
        try {
            return isRequiredItem(given, cost.itemStack());
        } finally {
            this.legacyconnector$cost = before;
        }
    }
}
