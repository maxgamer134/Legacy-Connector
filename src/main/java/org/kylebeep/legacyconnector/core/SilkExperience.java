package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/**
 * Silk Touch on a block that refuses it: the break event of Forge 1.7.10 and 1.12.2 took the experience away only where {@code canSilkHarvest} said yes, such a
 * block dropped its usual things and gave its experience. The game now takes it away for the enchantment alone.
 */
public interface SilkExperience {
    /** The experience of a break with Silk Touch the block refuses; null where the game's own answer holds. */
    Integer mcc$refusedSilkExperience(ServerLevel level, Player player, BlockPos pos, BlockState state, BlockEntity tile, ItemStack tool);

    /** The listeners of the game's drops for the hosted blocks of one version: what a handler of the break event set has the last word. */
    static void register(net.neoforged.bus.api.IEventBus bus, Class<? extends SilkExperience> kind) {
        bus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, BlockDropsEvent.class, e -> onDrops(e, kind));
        bus.addListener(BlockDropsEvent.class, BreakExperience::onDrops);
    }

    private static void onDrops(BlockDropsEvent e, Class<? extends SilkExperience> kind) {
        if (!kind.isInstance(e.getState().getBlock()) || !(e.getBreaker() instanceof Player player) || !BreakExperience.silkTouch(e.getLevel(), e.getTool())) return;
        Integer exp = kind.cast(e.getState().getBlock()).mcc$refusedSilkExperience(e.getLevel(), player, e.getPos(), e.getState(), e.getBlockEntity(), e.getTool());
        if (exp != null) e.setDroppedExperience(Math.max(0, exp));
    }
}
