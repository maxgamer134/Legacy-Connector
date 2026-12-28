package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.stats.Stats;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyDyeableLeatherItem;

/**
 * Washing the colour off a dyed item in a cauldron: up to 1.16 the cauldron did that for every {@code DyeableLeatherItem}. 1.17 has a table by item, in
 * which a mod of that version or newer enters its items itself.
 */
public final class CauldronWash1165 {
    private CauldronWash1165() {}

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(CauldronWash1165::register); // the table is a plain map: on the main thread, once the items are registered
    }

    private static void register() {
        var water = CauldronInteraction.WATER.map();
        for (var item : BuiltInRegistries.ITEM) {
            if (!(item instanceof LegacyDyeableLeatherItem dyeable) || !beforeTable(LegacyCallers.builtBy(item))) continue;
            water.putIfAbsent(item, (state, level, pos, player, hand, stack) -> {
                if (!wash(dyeable, stack, level.isClientSide())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
                if (!level.isClientSide()) {
                    player.awardStat(Stats.CLEAN_ARMOR);
                    LayeredCauldronBlock.lowerFillLevel(state, level, pos);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide());
            });
        }
    }

    /** Whether a mod for this Minecraft version relied on the cauldron knowing its items. */
    static boolean beforeTable(String version) {
        return version.startsWith("1.13") || version.startsWith("1.14") || version.startsWith("1.15") || version.startsWith("1.16");
    }

    /** Takes the colour off a stack; false when it has none. {@code ask} only looks (the client). */
    static boolean wash(LegacyDyeableLeatherItem item, ItemStack stack, boolean ask) {
        if (!item.hasCustomColor(stack)) return false;
        if (!ask) item.clearColor(stack);
        return true;
    }
}
