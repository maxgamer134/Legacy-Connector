package org.kylebeep.legacyconnector.compat.curios;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.core.EventRules;
import top.theillusivec4.curios.api.event.CurioDropsEvent;
import top.theillusivec4.curios.api.event.DropRulesEvent;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * Curios drops what a player wears before any old mod hears of the death. It still decides whether a bauble drops (its settings, a slot's rule, a mod of
 * today); one that does goes back into its slot until Baubles' turn in the old death event ({@link WaitingBaubles}). When nobody posts that event to the
 * old mods any more, because a mod of today cancelled the drops before them, the bauble stays worn, as it did under Baubles.
 */
final class DeathDrops {
    /** A Curios slot, in the order of Baubles' slot numbers. */
    record Place(String id, int index) {}

    private DeathDrops() {}

    static void listen(WaitingBaubles waiting, Supplier<List<Place>> places, Predicate<ItemStack> bauble) {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (DropRulesEvent e) -> {
            if (!(e.getEntity() instanceof Player player) || !oldEventFollows(player)) return;
            Map<Integer, ItemStack> worn = new LinkedHashMap<>();
            List<Place> all = places.get();
            for (int i = 0; i < all.size(); i++) {
                var stacks = stacks(e.getCurioHandler(), all.get(i));
                ItemStack stack = stacks == null ? ItemStack.EMPTY : stacks.getStackInSlot(all.get(i).index());
                if (!stack.isEmpty() && bauble.test(stack)) worn.put(i, stack);
            }
            waiting.dies(player, worn);
        });
        // the last one: a mod that takes the drops for itself (a grave) has them by now
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (CurioDropsEvent e) -> {
            if (!(e.getEntity() instanceof Player player) || !oldEventFollows(player)) return;
            List<Place> all = places.get();
            waiting.dropped(player, e.getDrops(), ItemEntity::getItem, (slot, stack) -> {
                var stacks = slot < all.size() ? stacks(e.getCurioHandler(), all.get(slot)) : null;
                if (stacks == null || !stacks.getStackInSlot(all.get(slot).index()).isEmpty()) return false;
                stacks.setStackInSlot(all.get(slot).index(), stack);
                return true;
            });
        });
    }

    private static boolean oldEventFollows(Player player) {
        return EventRules.postsDrops(true, player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY), player.isSpectator());
    }

    /** The slot's stacks, or null when the player has no such slot. */
    private static IDynamicStackHandler stacks(ICuriosItemHandler curios, Place place) {
        IDynamicStackHandler stacks = curios.getStacksHandler(place.id()).map(ICurioStacksHandler::getStacks).orElse(null);
        return stacks == null || place.index() < 0 || place.index() >= stacks.getSlots() ? null : stacks;
    }
}
