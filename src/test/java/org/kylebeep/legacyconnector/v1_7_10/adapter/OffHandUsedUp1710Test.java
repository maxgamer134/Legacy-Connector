package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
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

    private static legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer slots(EntityPlayer by) {
        return by.inventory;
    }

    /** In 1.7.10 the held item was the one in use: every way to it finds the bow in the off hand, and nothing else. */
    @Test
    void theHeldItemIsTheOneInUse() throws Exception {
        holding(InteractionHand.OFF_HAND);
        letGo((bow, by) -> {
            int held = legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer.mcc$get$currentItem(slots(by));
            var all = legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer.mcc$get$mainInventory(slots(by));
            for (ItemStack found : new ItemStack[] {by.getHeldItem(), by.getCurrentEquippedItem(), slots(by).getCurrentItem(), slots(by).getStackInSlot(held), all[held],
                    by.getEquipmentInSlot(0)}) assertSame(used, found.mcc$modern());
        });
        var after = (EntityPlayer) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(player);
        assertTrue(after.getHeldItem().mcc$modern().is(Items.DIAMOND));
    }

    /** What a mod writes into the slot of the held item does not go over the main hand's. */
    @Test
    void whatIsWrittenToTheHeldSlotGoesToTheOffHand() throws Exception {
        java.util.List<BiConsumer<Integer, EntityPlayer>> ways = java.util.List.of(
                (slot, by) -> slots(by).setInventorySlotContents(slot, null),
                (slot, by) -> legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer.mcc$storeSlot(
                        legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer.mcc$live$mainInventory(slots(by)), slot, null),
                (slot, by) -> slots(by).decrStackSize(slot, 1),
                (slot, by) -> slots(by).getStackInSlotOnClosing(slot),
                (slot, by) -> by.setCurrentItemOrArmor(0, null));
        for (var way : ways) {
            holding(InteractionHand.OFF_HAND);
            letGo((bow, by) -> way.accept(legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer.mcc$get$currentItem(slots(by)), by));
            onlyEmptied(InteractionHand.OFF_HAND);
        }
    }

    /** The slot the item in use stands for is no free slot, also with an empty main hand. */
    @Test
    void theHeldSlotIsNotOfferedAsFree() throws Exception {
        holding(InteractionHand.OFF_HAND);
        player.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        letGo((bow, by) -> {
            assertEquals(1, slots(by).getFirstEmptyStack());
            ItemStack.mcc$set$stackSize(bow, 0);
            assertEquals(1, slots(by).getFirstEmptyStack());
        });
    }

    /** What the player holds in the main hand is still his: a launcher in the off hand finds its ammunition there. */
    @Test
    void ammunitionInTheMainHandIsFound() throws Exception {
        holding(InteractionHand.OFF_HAND);
        letGo((bow, by) -> {
            var diamond = legacyconnector.v1_7_10.net.minecraft.init.Items.diamond;
            assertTrue(slots(by).hasItem(diamond));
            assertEquals(-1, slots(by).getInventorySlotContainItem(diamond), "the slot of that number is the bow's");
            assertTrue(slots(by).consumeInventoryItem(diamond));
        });
        assertEquals(2, player.getMainHandItem().getCount());
        assertSame(used, player.getOffhandItem());
    }

    /** Takes the held item for the bow, as handlers did, and ends the event. */
    public static final class TakesTheHeldItem {
        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void nock(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.ArrowNockEvent event) {
            event.result = event.entityPlayer.getHeldItem();
            event.setCanceled(true);
        }
    }

    /** A handler that gives the held item back for the bow: the bow stays in its hand, whatever the other one holds. */
    @Test
    void aHandlerThatTakesTheHeldItemForTheBow() throws Exception {
        var handler = new TakesTheHeldItem();
        var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        bus.register(handler);
        try {
            for (boolean empty : new boolean[] {false, true}) {
                for (InteractionHand hand : InteractionHand.values()) {
                    holding(hand);
                    if (empty) player.setItemInHand(other(hand), net.minecraft.world.item.ItemStack.EMPTY);
                    var own = new net.neoforged.neoforge.event.entity.player.ArrowNockEvent(player, used, hand, player.level(), true);
                    org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.mcc$arrowNock(own);
                    assertSame(used, own.getAction().getObject(), "the game's bow, " + hand);
                    var given = ItemCallbacks.use(legacyconnector.v1_7_10.net.minecraft.init.Items.bow, player.level(), player, hand);
                    assertSame(used, given.getObject(), "a mod's bow, " + hand);
                }
            }
        } finally {
            bus.unregister(handler);
        }
    }

    /** Empties the hand of the item every event is about, as handlers did that replace the game's own use of it. */
    public static final class EmptiesTheHand {
        final java.util.List<String> met = new java.util.ArrayList<>();

        private void empty(String event, EntityPlayer by) {
            met.add(event);
            assertTrue(by.getHeldItem().mcc$modern().is(Items.BOW), event);
            by.inventory.setInventorySlotContents(legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer.mcc$get$currentItem(by.inventory), null);
        }

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void hoe(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.UseHoeEvent event) {
            empty("hoe", event.entityPlayer);
        }

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void bonemeal(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.BonemealEvent event) {
            empty("bonemeal", event.entityPlayer);
        }

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void start(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Start event) {
            empty("start", event.entityPlayer);
        }

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void tick(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Tick event) {
            empty("tick", event.entityPlayer);
        }

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void stop(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Stop event) {
            empty("stop", event.entityPlayer);
        }

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void finish(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Finish event) {
            empty("finish", event.entityPlayer);
        }
    }

    /** What a handler writes to the held item in an event about the off hand's item does not go over the main hand's. */
    @Test
    void handlersOfOtherEventsMeetTheItemInUse() throws Exception {
        var handler = new EmptiesTheHand();
        var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        bus.register(handler);
        try {
            for (InteractionHand hand : InteractionHand.values()) {
                java.util.Map<String, Runnable> events = new java.util.LinkedHashMap<>();
                var at = net.minecraft.core.BlockPos.ZERO;
                var dirt = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
                events.put("hoe", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.mcc$useHoe(
                        new net.neoforged.neoforge.event.level.BlockEvent.BlockToolModificationEvent(dirt, new net.minecraft.world.item.context.UseOnContext(player.level(), player, hand, used,
                                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.ZERO, net.minecraft.core.Direction.UP, at, false)),
                                net.neoforged.neoforge.common.ItemAbilities.HOE_TILL, false)));
                events.put("bonemeal", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.mcc$bonemeal(
                        new net.neoforged.neoforge.event.entity.player.BonemealEvent(player, player.level(), at, dirt, used)));
                events.put("start", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.mcc$useStart(
                        new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start(player, used, hand, 20)));
                events.put("tick", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.mcc$useTick(
                        new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Tick(player, used, 20)));
                events.put("stop", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.mcc$useStop(
                        new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Stop(player, used, 20)));
                events.put("finish", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.mcc$useFinish(
                        new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish(player, used, 20, used)));
                for (var event : events.entrySet()) {
                    holding(hand);
                    handler.met.clear();
                    event.getValue().run();
                    assertEquals(java.util.List.of(event.getKey()), handler.met);
                    onlyEmptied(hand);
                }
            }
        } finally {
            bus.unregister(handler);
        }
    }
}
