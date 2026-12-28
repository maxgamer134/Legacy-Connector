package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.EffectCure;
import net.neoforged.neoforge.common.EffectCures;

/**
 * Forge 1.12.2's curative items as NeoForge's cures. A potion or an effect names the items that end it: the milk bucket unless the mod says otherwise,
 * often nothing. Milk is NeoForge's milk cure, any other item a cure of its own (the name the 1.7.10 layer uses). The modern cures the old game did not
 * have (honey, the totem) stay as they are.
 */
public final class Cures1122 {
    private static final String ITEM = "legacyconnector:item/";

    private Cures1122() {}

    /** The cure an item stands for, or null for none. */
    public static EffectCure cure(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() == Items.MILK_BUCKET) return EffectCures.MILK;
        var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
        return modern.isEmpty() ? null : EffectCure.get(ITEM + BuiltInRegistries.ITEM.getKey(modern.getItem()));
    }

    /** Makes {@code items} the ones among the cures. */
    public static void name(Set<EffectCure> cures, List<ItemStack> items) {
        cures.removeIf(Cures1122::isItem);
        if (items == null) return;
        for (ItemStack stack : items) {
            EffectCure cure = cure(stack);
            if (cure != null) cures.add(cure);
        }
    }

    /** The items among the cures, or null when it is the milk bucket alone (the default). */
    public static List<ItemStack> own(Set<EffectCure> cures) {
        List<ItemStack> items = new ArrayList<>();
        boolean milk = false;
        for (EffectCure cure : cures) {
            if (cure == EffectCures.MILK) milk = true;
            else if (cure.name().startsWith(ITEM)) {
                var id = Identifier.tryParse(cure.name().substring(ITEM.length()));
                var item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
                if (item != null) items.add(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(item)));
            }
        }
        if (milk && items.isEmpty()) return null;
        if (milk) items.add(0, new ItemStack(Items.MILK_BUCKET));
        return items;
    }

    /** What a new effect of {@code potion} is cured by, when the mod's potion answers {@code getCurativeItems}. */
    static void fill(Set<EffectCure> cures, Potion potion) {
        if (potion == null || !Hosts1122.overrides(potion.getClass(), "getCurativeItems")) return;
        List<ItemStack> items;
        try {
            items = potion.getCurativeItems();
        } catch (RuntimeException | LinkageError tooEarly) {
            return; // an effect made before the mod's items are there: the default
        }
        name(cures, items);
    }

    private static boolean isItem(EffectCure cure) {
        return cure == EffectCures.MILK || cure.name().startsWith(ITEM);
    }
}
