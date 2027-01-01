package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.function.BiConsumer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.ActingHand;

/** An item used up from the off hand empties that hand: 1.7.10 knew one hand, and what the main hand holds was lost. */
class OffHandUsedUp1710Test {
    private Player player;
    private net.minecraft.world.item.ItemStack used;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** A bow with one shot left in {@code hand}, three diamonds in the other. */
    private void holding(InteractionHand hand) throws Exception {
        player = AServerPlayer.source(BlocksLevel.of(Map.of()));
        used = new net.minecraft.world.item.ItemStack(Items.BOW);
        used.setDamageValue(used.getMaxDamage());
        player.setItemInHand(hand, used);
        player.setItemInHand(other(hand), new net.minecraft.world.item.ItemStack(Items.DIAMOND, 3));
    }

    private static InteractionHand other(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    private void letGo(BiConsumer<ItemStack, EntityPlayer> code) {
        ItemCallbacks.releaseUsing(new Item() {
            @Override
            public void onPlayerStoppedUsing(ItemStack stack, World world, EntityPlayer by, int left) {
                code.accept(stack, by);
            }
        }, used, player.level(), player, 0);
    }

    private void onlyEmptied(InteractionHand hand) {
        assertTrue(player.getItemInHand(hand).isEmpty(), "the bow is gone");
        assertEquals(3, player.getItemInHand(other(hand)).getCount(), "the diamonds stay");
    }

    @Test
    void theLastShotFromTheOffHand() throws Exception {
        holding(InteractionHand.OFF_HAND);
        letGo((bow, by) -> bow.damageItem(1, by));
        onlyEmptied(InteractionHand.OFF_HAND);
    }

    @Test
    void theLastShotFromTheMainHand() throws Exception {
        holding(InteractionHand.MAIN_HAND);
        letGo((bow, by) -> bow.damageItem(1, by));
        onlyEmptied(InteractionHand.MAIN_HAND);
    }

    /** The stack emptied the hand already; a mod that does it once more meant the same hand. */
    @Test
    void aModThatEmptiesTheHandOnceMore() throws Exception {
        holding(InteractionHand.OFF_HAND);
        letGo((bow, by) -> {
            bow.damageItem(1, by);
            by.destroyCurrentEquippedItem();
        });
        onlyEmptied(InteractionHand.OFF_HAND);
    }

    /** The mod counts nothing down, it empties the hand of the item that was clicked. */
    @Test
    void aClickedItemThatEmptiesTheHand() throws Exception {
        for (InteractionHand hand : InteractionHand.values()) {
            holding(hand);
            ItemCallbacks.use(new Item() {
                @Override
                public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer by) {
                    by.destroyCurrentEquippedItem();
                    return stack;
                }
            }, player.level(), player, hand);
            onlyEmptied(hand);
        }
    }

    /** Code that is no item's own: the stack that was used up tells, and the selected slot is meant where nothing was. */
    @Test
    void outsideAnItemsCode() throws Exception {
        holding(InteractionHand.OFF_HAND);
        var legacy = (EntityPlayer) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(player);
        ItemStack.mcc$set$stackSize(ItemStack.mcc$wrap(used), 0);
        legacy.destroyCurrentEquippedItem();
        onlyEmptied(InteractionHand.OFF_HAND);
        holding(InteractionHand.MAIN_HAND);
        ((EntityPlayer) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(player)).destroyCurrentEquippedItem();
        onlyEmptied(InteractionHand.MAIN_HAND);
    }

    /** The game's event of a destroyed item names the hand the bow was in. */
    @Test
    void theEventNamesTheHand() throws Exception {
        var told = new java.util.ArrayList<InteractionHand>();
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent> listener = e -> told.add(e.getHand());
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.start(); // it begins shut down
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent.class, listener);
        try {
            for (InteractionHand hand : InteractionHand.values()) {
                holding(hand);
                letGo((bow, by) -> bow.damageItem(1, by));
            }
        } finally {
            bus.unregister(listener);
        }
        assertEquals(java.util.List.of(InteractionHand.values()), told);
    }


    @Test
    void theHandIsKnownOnlyWhileTheItemsCodeRuns() throws Exception {
        holding(InteractionHand.OFF_HAND);
        letGo((bow, by) -> assertEquals(InteractionHand.OFF_HAND, ActingHand.of(player, null)));
        assertEquals(InteractionHand.MAIN_HAND, ActingHand.of(player, null));
        assertEquals(InteractionHand.OFF_HAND, ActingHand.of(player, used));
    }
}
