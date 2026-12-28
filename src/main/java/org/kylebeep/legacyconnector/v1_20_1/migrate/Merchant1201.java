package org.kylebeep.legacyconnector.v1_20_1.migrate;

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
        if (offers == null || villager == null || !org.kylebeep.legacyconnector.core.OldNbt.contains(villager, "Offers", Tag.TAG_COMPOUND)) return;
        CompoundTag offersTag = villager.getCompoundOrEmpty("Offers");
        ListTag recipes = org.kylebeep.legacyconnector.core.OldNbt.list(offersTag, "Recipes", Tag.TAG_COMPOUND);
        // the codec reads the whole list or nothing; a list of another length is not the one these offers came from
        if (recipes.size() == offers.size()) {
            for (int i = 0; i < offers.size(); i++) {
                MerchantOffer offer = offers.get(i);
                if ((Object) offer instanceof LegacyNbtHooks1201.Loaded l) l.lc$loaded(recipes.getCompoundOrEmpty(i));
            }
        }
        if ((Object) offers instanceof LegacyNbtHooks1201.Loaded l) l.lc$loaded(offersTag);
    }

    /** {@code new MerchantOffers(tag)} of 1.20.1 code: the list the codec read, then the old constructor's work points with their tags. */
    public static MerchantOffers fromTag(MerchantOffers offers, CompoundTag offersTag) {
        CompoundTag villager = new CompoundTag();
        villager.put("Offers", offersTag);
        loaded(offers, villager);
        return offers;
    }

    /** {@code offers.createTag()} of 1.20.1 code: the tag the codec wrote, with what the old method's injections add to the list and each offer. */
    public static CompoundTag toTag(MerchantOffers offers, CompoundTag written) {
        CompoundTag villager = new CompoundTag();
        villager.put("Offers", written);
        saved(offers, villager);
        return villager.getCompoundOrEmpty("Offers");
    }

    /**
     * After {@code copy()} of a list or an offer: 1.20.1 had no copy (its merchant packet held the list itself), so what legacy code keeps on the original
     * reaches the copy as 1.20.1 code reads it back, through the old tag work points (only what legacy injections add to the tag; nothing without them).
     */
    public static void copied(Object original, Object copy) {
        if (!(original instanceof LegacyNbtHooks1201.Saved s) || !(copy instanceof LegacyNbtHooks1201.Loaded l)) return;
        CompoundTag extra = s.createTag();
        if (extra != null && !extra.isEmpty()) l.lc$loaded(extra);
    }

    /** After a villager wrote its offers: what the list's old {@code createTag()} adds goes into the {@code Offers} tag, each offer's into its element. */
    public static void saved(MerchantOffers offers, CompoundTag villager) {
        if (offers == null || villager == null || !org.kylebeep.legacyconnector.core.OldNbt.contains(villager, "Offers", Tag.TAG_COMPOUND)) return;
        ListTag recipes = org.kylebeep.legacyconnector.core.OldNbt.list(villager.getCompoundOrEmpty("Offers"), "Recipes", Tag.TAG_COMPOUND);
        if ((Object) offers instanceof LegacyNbtHooks1201.Saved list) {
            CompoundTag extra = list.createTag();
            if (extra != null && !extra.isEmpty()) villager.getCompoundOrEmpty("Offers").merge(extra);
        }
        if (recipes.size() != offers.size()) return;
        for (int i = 0; i < offers.size(); i++) {
            if (!((Object) offers.get(i) instanceof LegacyNbtHooks1201.Saved s)) continue;
            CompoundTag extra = s.createTag();
            if (extra != null && !extra.isEmpty()) recipes.getCompoundOrEmpty(i).merge(extra);
        }
    }
}
