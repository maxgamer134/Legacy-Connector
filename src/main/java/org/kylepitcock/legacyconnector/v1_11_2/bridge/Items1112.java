package org.kylepitcock.legacyconnector.v1_11_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemEnchantedBook;

/**
 * 1.11.2 vanilla item constants whose type 1.12 widened to {@code Item}. A 1.11.2 jar reads them here (forward/1.11.2/member-manual.tsv, kind
 * {@code sfield}); each is the 1.12.2 shim's own constant, which is already of the narrower class. A holder of its own, so the vanilla
 * registries are first read when a mod reads the constant, never when another 1.11.2 helper class loads.
 */
public final class Items1112 {
    public static final ItemEnchantedBook ENCHANTED_BOOK = (ItemEnchantedBook) Items.ENCHANTED_BOOK;

    private Items1112() {
    }
}
