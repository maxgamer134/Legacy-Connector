package legacyconnector.v1_7_10.baubles.common.lib;

import legacyconnector.v1_7_10.baubles.common.BaublesConfig;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;

/** Baubles Expanded's test for a bauble that stays on a player who dies. */
public class ItemStackHelper {
    /** Whether the stack has one of the enchantments the pack lists ({@code soulBoundEnchantments} in {@code Baubles.cfg}). */
    public static boolean isSoulBound(ItemStack stack) {
        if (BaublesConfig.soulBoundEnchantments.length == 0) return false;
        NBTTagList enchantments = stack.getEnchantmentTagList();
        if (enchantments == null) return false;
        for (int i = 0; i < enchantments.tagCount(); i++) {
            int id = enchantments.getCompoundTagAt(i).getInteger("id");
            for (int kept : BaublesConfig.soulBoundEnchantments) if (id == kept) return true;
        }
        return false;
    }
}
