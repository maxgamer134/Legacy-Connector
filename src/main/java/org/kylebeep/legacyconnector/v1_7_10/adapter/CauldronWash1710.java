package org.kylebeep.legacyconnector.v1_7_10.adapter;

import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * Washing dyed armour in a cauldron: 1.7.10's cauldron called {@code removeColor} of any armour of the cloth material; the modern one has a table by
 * item, which knows the vanilla armour only. Armour without a colour is left alone (1.7.10 took a level of water for it all the same).
 */
public final class CauldronWash1710 {
    private CauldronWash1710() {}

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(CauldronWash1710::register); // the table is a plain map: on the main thread, once the items are registered
    }

    private static void register() {
        var water = CauldronInteraction.WATER.map();
        for (var item : BuiltInRegistries.ITEM) {
            if (item instanceof LegacyItemHolder hosted && hosted.legacyItem() instanceof ItemArmor armor && armor.getArmorMaterial() == ItemArmor.ArmorMaterial.CLOTH) {
                water.putIfAbsent(item, (state, level, pos, player, hand, stack) -> {
                    if (!wash(armor, stack, level.isClientSide())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
                    if (!level.isClientSide()) LayeredCauldronBlock.lowerFillLevel(state, level, pos);
                    return ItemInteractionResult.sidedSuccess(level.isClientSide());
                });
            }
        }
    }

    /** Takes the colour off a stack; false when it has none. {@code ask} only looks (the client). */
    static boolean wash(ItemArmor armor, ItemStack stack, boolean ask) {
        var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        if (view == null || !armor.hasColor(view)) return false;
        if (!ask) armor.removeColor(view);
        return true;
    }
}
