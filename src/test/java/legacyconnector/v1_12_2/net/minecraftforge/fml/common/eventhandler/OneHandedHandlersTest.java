package legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.UseHoeEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122;
import testmod1122.HandedPlayer;

/** A 1.8.9 mod knew one hand: in an event about the off hand's item its handler meets that item as the held one. A mod for 1.9 or newer gets the same event and knows both. */
class OneHandedHandlersTest {
    private ServerPlayer game;
    private EntityPlayer player;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    public static final class Handler {
        private final Consumer<EntityPlayer> code;
        int calls;

        Handler(Consumer<EntityPlayer> code) {
            this.code = code;
        }

        @SubscribeEvent
        public void hoe(UseHoeEvent event) {
            calls++;
            code.accept(event.getEntityPlayer());
        }
    }

    /** A hoe in {@code hand}, three diamonds in the other; a handler of a mod that knew one hand or both is told of the hoe. */
    private void told(boolean oneHanded, InteractionHand hand, Consumer<EntityPlayer> code) throws Exception {
        game = Allocated.of(ServerPlayer.class);
        Allocated.set(game, net.minecraft.world.entity.Entity.class, "level", Allocated.of(net.minecraft.server.level.ServerLevel.class));
        Allocated.set(game, net.minecraft.world.entity.player.Player.class, "inventory", new net.minecraft.world.entity.player.Inventory(game));
        var firstTick = net.minecraft.world.entity.Entity.class.getDeclaredField("firstTick"); // changes of the hand make no sound yet
        firstTick.setAccessible(true);
        firstTick.setBoolean(game, true);
        game.setItemInHand(hand, new net.minecraft.world.item.ItemStack(Items.IRON_HOE));
        game.setItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(Items.DIAMOND, 3));
        player = Allocated.of(HandedPlayer.class);
        player.mcc$entity = game;
        var mod = Allocated.of(LegacyModContainer1122.class);
        var said = new com.google.gson.JsonObject(); // what the loader writes down of the jar
        said.addProperty("modernId", "oldhands"); // the game knows the mod by this one
        if (oneHanded) said.addProperty("sourceVersion", "1.8.9");
        Allocated.set(mod, LegacyModContainer1122.class, "record", new org.kylebeep.legacyconnector.core.LegacyModRecord("1.12.2", "OldHands", "", null, null, said));
        var handler = new Handler(code);
        var before = LegacyModContainer1122.active();
        LegacyModContainer1122.setActive(mod);
        try {
            MinecraftForge.EVENT_BUS.register(handler);
        } finally {
            LegacyModContainer1122.setActive(before);
        }
        try {
            ForgeEvents1122.mcc$post(game, hand, new UseHoeEvent(player, Stacks1122.view(game.getItemInHand(hand)), null, BlockPos.ORIGIN));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(handler);
        }
        assertEquals(1, handler.calls);
        org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.flushAll();
    }

    private static boolean hoe(ItemStack stack) {
        return Stacks1122.toModern(stack).is(Items.IRON_HOE);
    }

    private static InventoryPlayer slots(EntityPlayer by) {
        return EntityPlayer.mcc$get$inventory(by);
    }

    @Test
    void theHeldItemIsTheOneInUse() throws Exception {
        for (InteractionHand hand : InteractionHand.values()) {
            told(true, hand, by -> {
                int held = InventoryPlayer.mcc$get$currentItem(slots(by));
                for (ItemStack found : new ItemStack[] {by.getHeldItem(), by.getCurrentEquippedItem(), by.getHeldItemMainhand(), slots(by).getCurrentItem(), slots(by).getStackInSlot(held),
                        InventoryPlayer.mcc$get$mainInventory(slots(by)).get(held)}) assertTrue(hoe(found), hand + " " + found);
            });
        }
        assertSame(Items.IRON_HOE, game.getOffhandItem().getItem());
        assertEquals(3, game.getMainHandItem().getCount());
    }

    @Test
    void whatIsWrittenToTheHeldItemLeavesTheOtherHandAlone() throws Exception {
        java.util.List<Consumer<EntityPlayer>> ways = java.util.List.of(
                by -> slots(by).setInventorySlotContents(InventoryPlayer.mcc$get$currentItem(slots(by)), ItemStack.EMPTY),
                by -> InventoryPlayer.mcc$get$mainInventory(slots(by)).set(InventoryPlayer.mcc$get$currentItem(slots(by)), ItemStack.EMPTY),
                by -> slots(by).decrStackSize(InventoryPlayer.mcc$get$currentItem(slots(by)), 1),
                by -> slots(by).removeStackFromSlot(InventoryPlayer.mcc$get$currentItem(slots(by))),
                by -> by.setCurrentItemOrArmor(0, ItemStack.EMPTY));
        for (InteractionHand hand : InteractionHand.values()) {
            for (var way : ways) {
                told(true, hand, way);
                int at = ways.indexOf(way);
                assertTrue(game.getItemInHand(hand).isEmpty(), hand + " way " + at);
                assertEquals(3, game.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).getCount(), hand + " way " + at);
            }
        }
    }

    /** The mods in between are not touched: main hand is main hand. */
    @Test
    void aModThatKnowsBothHandsSeesThemAsTheyAre() throws Exception {
        told(false, InteractionHand.OFF_HAND, by -> {
            assertTrue(!hoe(by.getHeldItem(EnumHand.MAIN_HAND)));
            assertTrue(hoe(by.getHeldItem(EnumHand.OFF_HAND)));
            assertTrue(!hoe(slots(by).getCurrentItem()));
            slots(by).setInventorySlotContents(InventoryPlayer.mcc$get$currentItem(slots(by)), ItemStack.EMPTY);
        });
        assertTrue(game.getMainHandItem().isEmpty());
        assertSame(Items.IRON_HOE, game.getOffhandItem().getItem());
    }

    @Test
    void theHandIsKnownOnlyWhileTheHandlerRuns() throws Exception {
        told(true, InteractionHand.OFF_HAND, by -> assertEquals(0, org.kylebeep.legacyconnector.core.ActingHand.oneHandedSlot(game)));
        assertEquals(-1, org.kylebeep.legacyconnector.core.ActingHand.oneHandedSlot(game));
    }
}
