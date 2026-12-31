package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.Enchantments1710;

/**
 * The enchanting table's list for the enchantments of 1.7.10 and 1.12.2 mods. Their table asked each one at every use whether it goes on the item, its
 * lowest and highest level and what a level costs; the generated 1.21.1 entry holds what they answered at registration, so an answer that follows
 * the mod's configuration, progress or world stayed as it was.
 * Which the table offers at all is the tag's, but for the treasures of 1.12.2 ({@link Enchantments1122#atTable}).
 */
public final class LiveEnchantments {
    /** The answer for an enchantment that is no old mod's. */
    public static final int NOT_ASKED = -1;

    private LiveEnchantments() {}

    /** Forge's getEnchantmentDatas (1.12.2) and mapEnchantmentData (1.7.10): the highest level whose costs the table's power lies between; 0 for none. */
    public static int level(int power, int min, int max, java.util.function.IntUnaryOperator least, java.util.function.IntUnaryOperator most) {
        for (int level = Math.min(max, 255); level >= Math.max(min, 1); level--) {
            if (power >= least.applyAsInt(level) && power <= most.applyAsInt(level)) return level;
        }
        return 0;
    }

    /** {@code found}, the game's list, with the entries of old mods' enchantments made from what they answer now. */
    public static List<EnchantmentInstance> asked(List<EnchantmentInstance> found, int power, ItemStack stack, List<Holder<Enchantment>> offered) {
        List<EnchantmentInstance> own = null;
        Set<Holder<Enchantment>> asked = null;
        boolean book = stack.is(Items.BOOK);
        for (Holder<Enchantment> holder : offered) {
            int level = LegacyMods.hasFamily("1.12.2") ? Enchantments1122.tableLevel(holder, power, stack, book) : NOT_ASKED;
            if (level == NOT_ASKED && LegacyMods.hasFamily("1.7.10")) level = Enchantments1710.tableLevel(holder, power, stack, book);
            if (level == NOT_ASKED) continue;
            if (own == null) {
                own = new ArrayList<>();
                asked = new HashSet<>();
            }
            if (asked.add(holder) && level > 0) own.add(new EnchantmentInstance(holder, level));
        }
        if (own == null) return found;
        List<EnchantmentInstance> all = new ArrayList<>(found.size() + own.size());
        for (EnchantmentInstance e : found) if (!asked.contains(e.enchantment)) all.add(e);
        all.addAll(own);
        return all;
    }
}
