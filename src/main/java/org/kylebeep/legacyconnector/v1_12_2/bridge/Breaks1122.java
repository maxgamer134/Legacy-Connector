package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.kylebeep.legacyconnector.core.BreakExperience;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;

/**
 * A player breaks a block, in the order of Forge 1.12.2's {@code PlayerInteractionManager.tryHarvestBlock}: the break event, then the held item's
 * {@code onBlockStartBreak} (shears take a shearable block there, a mod's shears in their own way), then the block goes and gives its drops and the
 * experience the event holds. {@code ForgeHooks.onBlockBreakEvent} alone, which tools ask for each further block they mean to break, only posts the event.
 */
final class Breaks1122 {
    /** Set while a legacy item's onBlockStartBreak runs, so the blocks it breaks do not start it again. */
    private static final ThreadLocal<Boolean> START_BREAK = ThreadLocal.withInitial(() -> false);

    private Breaks1122() {}

    static void register(IEventBus bus) {
        bus.addListener(BlockEvent.BreakEvent.class, Breaks1122::post);
        // NeoForge has no Item.onBlockStartBreak: after the break event, true cancels the break
        bus.addListener(EventPriority.LOWEST, BlockEvent.BreakEvent.class, Breaks1122::askItem);
        // what ItemShears.onBlockStartBreak did, for the shears whose item has not done it (after the item: same priority, registered later)
        bus.addListener(EventPriority.LOWEST, BlockEvent.BreakEvent.class, e -> {
            if (!ForgeHooks.mcc$inLegacyBreak()) Shears1122.onBreak(e);
        });
        org.kylebeep.legacyconnector.core.SilkExperience.register(bus, org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block.class);
    }

    private static void post(BlockEvent.BreakEvent e) {
        var asked = ForgeHooks.mcc$takePendingBreak();
        if (!EventBridge1122.wants(legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.BreakEvent.class)) return;
        if (asked != null) {
            if (EventBridge1122.post(asked)) e.setCanceled(true);
            return;
        }
        if (!(e.getLevel() instanceof Level level)) return;
        var state = StatesBridge1122.toLegacy(e.getState());
        if (state == null) return; // a block 1.12 never had
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.BreakEvent(WorldBridge1122.wrap(level),
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(e.getPos()), state, EventBridge1122.player(e.getPlayer()));
        if (EventBridge1122.post(event)) e.setCanceled(true);
        else if (event.mcc$expSet()) BreakExperience.set(level, e.getPos(), event.getExpToDrop(), e.getPlayer());
    }

    private static void askItem(BlockEvent.BreakEvent e) {
        if (e.isCanceled() || START_BREAK.get() || ForgeHooks.mcc$inLegacyBreak() || !(e.getPlayer() instanceof ServerPlayer player)) return;
        var stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof Legacy1122Item item)) return;
        START_BREAK.set(true);
        try {
            if (item.mcc$blockStartBreak(stack, e.getPos(), player)) e.setCanceled(true);
        } finally {
            START_BREAK.set(false);
        }
    }
}
