package org.kylebeep.legacyconnector.v1_12_2.adapter;

import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.stats.Stats;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/**
 * Washing dyed armour in a cauldron: 1.12.2's cauldron asked any armour of the leather material {@code hasColor} and {@code removeColor}; the modern
 * one has a table by item, which knows the vanilla armour only.
 */
public final class CauldronWash1122 {
    private CauldronWash1122() {}

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(CauldronWash1122::register); // the table is a plain map: on the main thread, once the items are registered
    }

    private static void register() {
        var water = CauldronInteraction.WATER.map();
        for (var item : BuiltInRegistries.ITEM) {
            if (item instanceof Legacy1122Item hosted && hosted.legacy() instanceof ItemArmor armor && armor.getArmorMaterial() == ItemArmor.ArmorMaterial.LEATHER) {
                water.putIfAbsent(item, (state, level, pos, player, hand, stack) -> {
                    if (!wash(armor, stack, level.isClientSide())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
                    if (!level.isClientSide()) {
                        player.awardStat(Stats.CLEAN_ARMOR);
                        LayeredCauldronBlock.lowerFillLevel(state, level, pos);
                    }
                    return ItemInteractionResult.sidedSuccess(level.isClientSide());
                });
            }
        }
    }

    /** Takes the colour off a stack; false when it has none. {@code ask} only looks (the client). */
    static boolean wash(ItemArmor armor, ItemStack stack, boolean ask) {
        var view = Stacks1122.view(stack);
        try {
            if (!armor.hasColor(view)) return false;
            if (!ask) armor.removeColor(view);
            return true;
        } finally {
            Stacks1122.flushViews();
        }
    }
}
