package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import org.kylebeep.legacyconnector.core.ItemPickups;
import org.kylebeep.legacyconnector.v1_12_2.entity.Host1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122;

/** 1.12.2's two pickup events, by the rules of Forge's {@code EntityItem.onCollideWithPlayer}. */
public final class Pickups1122 {
    private Pickups1122() {}

    /** {@code EntityItemPickupEvent}; {@code post} answers whether it was cancelled. */
    static void ask(ItemEntityPickupEvent.Pre e, java.util.function.Predicate<Event> post) {
        if (e.getItemEntity() instanceof Host1122) return; // EntityItem.onCollideWithPlayer posts its own
        if (!MinecraftForge.EVENT_BUS.mcc$hasListeners(EntityItemPickupEvent.class) || !ItemPickups.asks(e)) return;
        ItemEntity entity = e.getItemEntity();
        if (!(EntityBridge1122.wrap(e.getPlayer()) instanceof EntityPlayer player) || !(EntityBridge1122.wrap(entity) instanceof EntityItem item)) return;
        ItemStack games = entity.getItem(), before = games.copy();
        var shown = item.getItem();
        var event = new EntityItemPickupEvent(player, item);
        boolean cancelled = post.test(event);
        // the handlers changed legacy stacks: the item's and those of the inventory have to reach the game before it goes on, or it adds what a
        // backpack has just taken a second time
        boolean sameStack = item.getItem() == shown;
        LiveStacks1122.flushAll();
        Stacks1122.flushViews();
        // the old game went on with the stack it had read before the event, also when a handler had put another one into the entity
        ItemStack stack = sameStack ? entity.getItem() : games;
        boolean allow = event.getResult() == Event.Result.ALLOW;
        if (!cancelled && !allow && stack == games && !stack.isEmpty()) return;
        e.setCanPickup(TriState.FALSE);
        if (!cancelled) ItemPickups.rest1122(ItemPickups.ground(entity, e.getPlayer(), () -> {}), allow, stack, before);
    }

    /** {@code PlayerEvent.ItemPickupEvent}: {@code original} less what the entity still holds; nothing when a mod took the item itself. */
    static void tell(Player player, ItemEntity entity, ItemStack original, ItemStack left, java.util.function.Predicate<Event> post) {
        if (entity instanceof Host1122) return; // told by EntityItem.onCollideWithPlayer already
        if (!MinecraftForge.EVENT_BUS.mcc$hasListeners(PlayerEvent.ItemPickupEvent.class) || !(EntityBridge1122.wrap(player) instanceof EntityPlayer taker)) return;
        ItemStack picked = original.copyWithCount(Math.max(0, original.getCount() - left.getCount()));
        post.test(new PlayerEvent.ItemPickupEvent(taker, EntityBridge1122.wrap(entity) instanceof EntityItem item ? item : null, Stacks1122.fromModern(picked)));
    }

    /** Only a part of the stack found room: 1.12.2 told its mods, NeoForge posts nothing. */
    public static void partly(Player player, ItemEntity entity, ItemStack original) {
        tell(player, entity, original, entity.getItem(), EventBridge1122::postPickup);
    }
}
