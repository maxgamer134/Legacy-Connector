package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * Merchant offers of 1.20.1 and older mods on 1.21.1. The offer constructors take {@link ItemCost}s where they took stacks ({@code M} row: the old handler gets
 * the cost's stack), and offers are read and written by codecs where 1.20.1 had {@code MerchantOffer(CompoundTag)}, {@code MerchantOffers(CompoundTag)} and
 * {@code createTag()}: the layer puts those work points back ({@link LegacyNbtHooks1201}) and calls them where a villager reads and writes its
 * {@code Offers} tag, with each offer's own element of the {@code Recipes} list, so data mods keep in an offer's tag survives a save.
 */
public final class Merchant1201 {
    private Merchant1201() {}

    /** An {@code ItemCost} parameter as the stack 1.20.1 passed. */
    public static ItemStack costStack(ItemCost cost) {
        return cost == null ? ItemStack.EMPTY : cost.itemStack();
    }

    /** The optional second cost as the stack 1.20.1 passed (empty when there is none). */
    public static ItemStack optionalCostStack(Optional<ItemCost> cost) {
        return cost == null ? ItemStack.EMPTY : cost.map(ItemCost::itemStack).orElse(ItemStack.EMPTY);
    }

    /** After a villager read its offers: each offer's and the list's old NBT constructor work point, with their tags. */
    public static void loaded(MerchantOffers offers, CompoundTag villager) {
        if (offers == null || villager == null || !villager.contains("Offers", Tag.TAG_COMPOUND)) return;
        CompoundTag offersTag = villager.getCompound("Offers");
        ListTag recipes = offersTag.getList("Recipes", Tag.TAG_COMPOUND);
        // the codec reads the whole list or nothing; a list of another length is not the one these offers came from
        if (recipes.size() == offers.size()) {
            for (int i = 0; i < offers.size(); i++) {
                MerchantOffer offer = offers.get(i);
                if ((Object) offer instanceof LegacyNbtHooks1201.Loaded l) l.lc$loaded(recipes.getCompound(i));
            }
        }
        if ((Object) offers instanceof LegacyNbtHooks1201.Loaded l) l.lc$loaded(offersTag);
    }

    /** After a villager wrote its offers: what each offer's old {@code createTag()} adds goes into its element of the list. */
    public static void saved(MerchantOffers offers, CompoundTag villager) {
        if (offers == null || villager == null || !villager.contains("Offers", Tag.TAG_COMPOUND)) return;
        ListTag recipes = villager.getCompound("Offers").getList("Recipes", Tag.TAG_COMPOUND);
        if (recipes.size() != offers.size()) return;
        for (int i = 0; i < offers.size(); i++) {
            if (!((Object) offers.get(i) instanceof LegacyNbtHooks1201.Saved s)) continue;
            CompoundTag extra = s.createTag();
            if (extra != null && !extra.isEmpty()) recipes.getCompound(i).merge(extra);
        }
    }
}
