package org.kylebeep.legacyconnector.fabric.v1_16_5;

import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.fabric.v1_20_1.FabricRemoved;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;

/** The mining speed of a {@link LegacyDynamicAttributeTool} ({@code forward/fabric-1.16.5/mc-defaults.tsv}). */
public final class DynamicTools1165 {
    private DynamicTools1165() {}

    public static float destroySpeed(Object item, ItemStack stack, BlockState state) {
        if (item instanceof LegacyDynamicAttributeTool tool) {
            int needed = FabricRemoved.getRequiredMiningLevel(state);
            if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) return speed(tool, LegacyToolTags.PICKAXES, needed, stack, state);
            if (state.is(BlockTags.MINEABLE_WITH_AXE)) return speed(tool, LegacyToolTags.AXES, needed, stack, state);
            if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) return speed(tool, LegacyToolTags.SHOVELS, needed, stack, state);
            if (state.is(BlockTags.MINEABLE_WITH_HOE)) return speed(tool, LegacyToolTags.HOES, needed, stack, state);
        }
        Tool component = stack.get(DataComponents.TOOL);   // what Item's own method answers
        return component != null ? component.getMiningSpeed(state) : 1.0F;
    }

    private static float speed(LegacyDynamicAttributeTool tool, Tag1171<Item> tag, int needed, ItemStack stack, BlockState state) {
        return tool.getMiningLevel(tag, state, stack, null) >= needed ? tool.getMiningSpeedMultiplier(tag, state, stack, null) : 1.0F;
    }
}
