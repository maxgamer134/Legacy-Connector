package org.kylebeep.legacyconnector.v1_20_1;

import legacyconnector.v1_20_1.ForgeApi1201;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.BonemealEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.PlayerEvent$ItemPickupEvent;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.minecraft.util.TriState;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;

/**
 * Forge's pickup and bonemeal events for mods up to 1.20.1, with the rules of Forge's {@code ItemEntity.playerTouch} and {@code ForgeEventFactory}
 * (read in Forge 1.16.5-36.2.39, 1.18.2-40.2.10, 1.19.2-43.2.11 and 1.20.1-47.4.0, which agree on them).
 */
public final class PlayerItemEvents1201 {
    private PlayerItemEvents1201() {}

    /** The stack the next {@code ItemPickupEvent} holds, when the caller says it; otherwise it is counted from NeoForge's event. */
    private static final ThreadLocal<ItemStack> PICKED = new ThreadLocal<>();

    /**
     * {@code EntityItemPickupEvent}: asked once the pickup delay is over (NeoForge asks during it too). Cancelling refuses the pickup and {@code DENY} never did
     * anything. {@code ALLOW} says the mod took the item: nothing goes into the inventory, the rest of the pickup happens as usual, for the item's
     * target player only
     * (or as {@link #mayTake} says).
     */
    static void onPickup(ItemEntityPickupEvent.Pre e) {
        ItemEntity entity = e.getItemEntity();
        Player player = e.getPlayer();
        if (entity.hasPickUpDelay()) return;
        ItemStack stack = entity.getItem();
        Item item = stack.getItem();
        EntityItemPickupEvent old = new EntityItemPickupEvent(player, entity);
        NeoForge.EVENT_BUS.post(old);
        if (old.isCanceled()) {
            e.setCanPickup(TriState.FALSE);
        } else if (result(old, old.getResult()) == Event$Result.ALLOW) {
            e.setCanPickup(TriState.FALSE);
            boolean own = entity.getTarget() == null || entity.getTarget().equals(player.getUUID());
            if (!entity.hasPickUpDelay() && (own || mayTake(old.lc$resultFrom, entity.lifespan - entity.getAge()))) taken(entity, player, stack, item);
        }
    }

    /**
     * Whether a mod written for {@code version} could take an item meant for another player with {@code ticksLeft} ticks to live: in its last 200 ticks
     * anybody could (Forge 1.16.5, 1.18.2 and 1.19.2), in 1.20.1 nobody.
     */
    static boolean mayTake(String version, int ticksLeft) {
        return ticksLeft <= 200 && !version.isEmpty() && !version.equals("1.20") && !version.startsWith("1.20.");
    }

    /** What {@code playerTouch} did after the inventory: with the item taken by the mod it counts none, and an entity the mod emptied goes. */
    private static void taken(ItemEntity entity, Player player, ItemStack stack, Item item) {
        ItemStack copy = stack.copy();
        int count = copy.getCount() - stack.getCount();
        copy.setCount(count);
        firePickup(player, entity, copy);
        player.take(entity, count);
        if (stack.isEmpty()) {
            entity.discard();
            stack.setCount(count);
        }
        player.awardStat(Stats.ITEM_PICKED_UP.get(item), count);
        player.onItemPickup(entity);
    }

    /** {@code ForgeEventFactory.firePlayerItemPickupEvent}: legacy listeners get exactly {@code picked}; NeoForge's own event is posted for the others. */
    public static void firePickup(Player player, ItemEntity entity, ItemStack picked) {
        ItemStack outer = PICKED.get();
        PICKED.set(picked);
        try {
            EventHooks.fireItemPickupPost(entity, player, picked);
        } finally {
            if (outer == null) PICKED.remove();
            else PICKED.set(outer);
        }
    }

    static void onPickedUp(ItemEntityPickupEvent.Post e) {
        ItemStack picked = PICKED.get();
        PICKED.remove();   // a pickup a listener causes counts its own
        try {
            NeoForge.EVENT_BUS.post(new PlayerEvent$ItemPickupEvent(e.getPlayer(), e.getItemEntity(), picked != null ? picked : picked(e.getOriginalStack(), e.getCurrentStack())));
        } finally {
            if (picked != null) PICKED.set(picked);
        }
    }

    /** The part of {@code original} that is no longer in the item entity. */
    static ItemStack picked(ItemStack original, ItemStack left) {
        ItemStack out = original.copy();
        out.setCount(original.getCount() - left.getCount());
        return out;
    }

    /** {@code onApplyBonemeal}: cancelled refuses, {@code ALLOW} uses one bonemeal up and counts as done. A dispenser's was applied by the game's fake player. */
    static void onBonemeal(net.neoforged.neoforge.event.entity.player.BonemealEvent e) {
        Player player = e.getPlayer();
        if (player == null && e.getLevel() instanceof ServerLevel level) player = FakePlayerFactory.getMinecraft(level);
        BonemealEvent old = new BonemealEvent(player, e.getLevel(), e.getPos(), e.getState(), e.getStack());
        NeoForge.EVENT_BUS.post(old);
        if (old.isCanceled()) {
            e.setSuccessful(false);
        } else if (result(old, Event$Result.DEFAULT) == Event$Result.ALLOW) {
            if (!e.getLevel().isClientSide()) e.getStack().shrink(1);
            e.setSuccessful(true);
        }
    }

    /** A translated mod's {@code setResult} is stored beside the event ({@code ForgeApi1201.eventSetResult}). */
    static Event$Result result(Object event, Event$Result own) {
        Event$Result stored = ForgeApi1201.storedResult(event);
        return stored != null ? stored : own;
    }
}
