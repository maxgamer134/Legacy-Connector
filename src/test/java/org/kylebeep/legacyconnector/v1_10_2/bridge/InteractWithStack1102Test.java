package org.kylebeep.legacyconnector.v1_10_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122;
import testmod1122.HandedPlayer;

/** {@code EntityPlayer.interact(entity, stack, hand)} up to 1.10.2: the click is made with the stack passed. The player's hand is a real slot of the game. */
class InteractWithStack1102Test {
    private ServerPlayer game;
    private HandedPlayer player;
    private net.minecraft.world.item.ItemStack held;

    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @BeforeEach
    void aPlayerWithFourSticks() throws Exception {
        game = Allocated.of(ServerPlayer.class);
        var level = Allocated.of(net.minecraft.server.level.ServerLevel.class);
        Allocated.set(game, net.minecraft.world.entity.Entity.class, "level", level);
        Allocated.set(game, net.minecraft.world.entity.player.Player.class, "inventory", new Inventory(game));
        var firstTick = net.minecraft.world.entity.Entity.class.getDeclaredField("firstTick"); // changes of the hand make no sound yet
        firstTick.setAccessible(true);
        firstTick.setBoolean(game, true);
        held = new net.minecraft.world.item.ItemStack(Items.STICK, 4);
        game.getInventory().items.set(0, held);
        player = Allocated.of(HandedPlayer.class);
        player.mcc$entity = game;
    }

    private net.minecraft.world.item.ItemStack inHand() {
        return game.getItemInHand(InteractionHand.MAIN_HAND);
    }

    private void click(ItemStack stack) {
        // on a thread of the server, as in the game: the stacks handed out are written back by side
        java.util.concurrent.FutureTask<Object> click = new java.util.concurrent.FutureTask<>(() -> Redirects1102.interact(player, null, stack, EnumHand.MAIN_HAND));
        net.neoforged.fml.util.thread.SidedThreadGroups.SERVER.newThread(click).start();
        try {
            click.get();
        } catch (java.util.concurrent.ExecutionException e) {
            throw new AssertionError(e.getCause());
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What a mod gives for the last one in the hand goes beside it: the mod hands the used-up stack back, and the game clears the hand. */
    @Test
    void whatAModGivesForTheLastOneGoesBesideIt() {
        var inventory = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player);
        ItemStack hand = player.getHeldItem(EnumHand.MAIN_HAND);
        Redirects1102.setStackSize(hand, 3);
        assertEquals(3, inHand().getCount());
        Redirects1102.setStackSize(hand, 0);
        assertEquals(1, inventory.getFirstEmptyStack());
        assertTrue(inventory.addItemStackToInventory(apples(2)));
        game.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        assertSame(Items.APPLE, game.getInventory().items.get(1).getItem());
        assertEquals(2, game.getInventory().items.get(1).getCount());
        assertEquals(0, inventory.getFirstEmptyStack());
    }

    @Test
    void whatForgeGivesForTheLastOneGoesBesideItToo() throws Exception {
        Allocated.set(game, net.minecraft.world.entity.Entity.class, "level", org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()));
        Allocated.set(game, net.minecraft.world.entity.Entity.class, "position", net.minecraft.world.phys.Vec3.ZERO);
        Allocated.set(game, net.minecraft.world.entity.player.Player.class, "containerMenu", new net.minecraft.world.inventory.AbstractContainerMenu(null, 0) {
            @Override
            public net.minecraft.world.item.ItemStack quickMoveStack(net.minecraft.world.entity.player.Player who, int slot) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(net.minecraft.world.entity.player.Player who) {
                return true;
            }
        });
        Redirects1102.setStackSize(player.getHeldItem(EnumHand.MAIN_HAND), 0);
        legacyconnector.v1_12_2.net.minecraftforge.items.ItemHandlerHelper.giveItemToPlayer(player, apples(2), 0);
        assertTrue(inHand().isEmpty());
        assertSame(Items.APPLE, game.getInventory().items.get(1).getItem());
        assertEquals(2, game.getInventory().items.get(1).getCount());
    }

    private java.util.List<legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandler> handlers() {
        return java.util.List.of(new legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.PlayerMainInvWrapper(inventory()),
                new legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.InvWrapper(inventory()), inventory().mcc$itemHandler(null));
    }

    /** Forge's other way into the inventory: the item handlers met the used-up stack in its slot and refused another item there. */
    @Test
    void whatGoesInThroughAnItemHandlerGoesBesideTheUsedUpOne() throws Exception {
        for (int which = 0; which < 3; which++) {
            aPlayerWithFourSticks();
            var handler = handlers().get(which);
            Redirects1102.setStackSize(player.getHeldItem(EnumHand.MAIN_HAND), 0);
            assertEquals(2, handler.insertItem(0, apples(2), true).getCount(), "asked");
            assertTrue(legacyconnector.v1_12_2.net.minecraftforge.items.ItemHandlerHelper.insertItem(handler, apples(2), false).isEmpty());
            game.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
            assertSame(Items.APPLE, game.getInventory().items.get(1).getItem());
            assertEquals(2, game.getInventory().items.get(1).getCount());
            assertTrue(handler.insertItem(0, apples(3), false).isEmpty(), "a slot that is really empty takes it");
            assertEquals(3, game.getInventory().items.get(0).getCount());
        }
    }

    @Test
    void moreOfTheUsedUpItemGoesOntoItThroughAnItemHandler() throws Exception {
        for (int which = 0; which < 3; which++) {
            aPlayerWithFourSticks();
            var handler = handlers().get(which);
            Redirects1102.setStackSize(player.getHeldItem(EnumHand.MAIN_HAND), 0);
            ItemStack sticks = new ItemStack(Item.getByNameOrId("minecraft:stick"), 5);
            assertTrue(handler.insertItem(0, sticks, true).isEmpty());
            assertTrue(held.isEmpty(), "only asked");
            assertTrue(handler.insertItem(0, sticks, false).isEmpty());
            assertSame(held, game.getInventory().items.get(0));
            assertEquals(5, held.getCount());
        }
    }

    /** The last one is split off the hand, filled and given back, and the mod clears the hand after. */
    @Test
    void whatIsGivenForTheLastOneSplitOffStays() {
        var inventory = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player);
        Redirects1102.splitStack(player.getHeldItem(EnumHand.MAIN_HAND), 4);
        assertTrue(inHand().isEmpty());
        assertTrue(inventory.addItemStackToInventory(apples(2)));
        game.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        assertSame(Items.APPLE, game.getInventory().items.get(1).getItem());
    }

    private legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer inventory() {
        return legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player);
    }

    /** 1.10.2 looked for a slot without a stack: one of 0 is a stack in any slot. */
    @Test
    void everyUsedUpStackKeepsItsSlot() {
        var second = new net.minecraft.world.item.ItemStack(Items.PAPER, 1);
        game.getInventory().items.set(1, second);
        Redirects1102.setStackSize(player.getHeldItem(EnumHand.MAIN_HAND), 0);
        Redirects1102.setStackSize(Stacks1122.view(second), 0);
        assertEquals(2, inventory().getFirstEmptyStack());
        assertTrue(inventory().addItemStackToInventory(apples(2)));
        assertSame(Items.APPLE, game.getInventory().items.get(2).getItem());
        assertSame(held, game.getInventory().items.get(0));
        assertSame(second, game.getInventory().items.get(1));
    }

    /** One of the game's own tools breaks by the mod's {@code damageItem}: 1.10.2 counted it down in place. */
    @Test
    void aToolTheModBreaksKeepsItsSlot() {
        var shovel = new net.minecraft.world.item.ItemStack(Items.WOODEN_SHOVEL);
        game.getInventory().items.set(0, shovel);
        Redirects1102.damageItem(Stacks1122.view(shovel), 1000, null);
        assertTrue(shovel.isEmpty());
        assertEquals(1, inventory().getFirstEmptyStack());
    }

    /** Worn and not broken, nothing is used up. */
    @Test
    void aToolTheModWearsStays() {
        var shovel = new net.minecraft.world.item.ItemStack(Items.WOODEN_SHOVEL);
        game.getInventory().items.set(0, shovel);
        Redirects1102.damageItem(Stacks1122.view(shovel), 1, null);
        assertEquals(1, shovel.getCount());
        assertEquals(1, shovel.getDamageValue());
    }

    /** The same item goes onto the used-up stack; since 1.9 the hand is asked first, then the off hand, then the slots from the left. */
    @Test
    void theSameItemGoesOntoTheUsedUpStack() {
        game.getInventory().items.set(2, new net.minecraft.world.item.ItemStack(Items.STICK, 3));
        game.getInventory().selected = 4;
        var hand = new net.minecraft.world.item.ItemStack(Items.STICK, 1);
        game.getInventory().items.set(4, hand);
        Redirects1102.setStackSize(Stacks1122.view(hand), 0);
        assertTrue(inventory().addItemStackToInventory(new ItemStack(Item.getByNameOrId("minecraft:stick"), 5)));
        assertSame(hand, game.getInventory().items.get(4));
        assertEquals(5, hand.getCount());
        assertEquals(4, held.getCount());
        assertEquals(3, game.getInventory().items.get(2).getCount());
    }

    @Test
    void theSameItemGoesOntoTheUsedUpStackInTheOffHand() {
        var off = new net.minecraft.world.item.ItemStack(Items.APPLE, 1);
        game.getInventory().offhand.set(0, off);
        Redirects1102.setStackSize(Stacks1122.view(off), 0);
        assertTrue(inventory().addItemStackToInventory(apples(3)));
        assertSame(off, game.getInventory().offhand.get(0));
        assertEquals(3, off.getCount());
    }

    /** Eats the last bowl of a food made for {@code version} that gives its bowl back after the game's own part, as the game does it; the bowls left. */
    private int bowlsAfterTheLastMeal(String version) throws Exception {
        Allocated.set(game, net.minecraft.world.entity.Entity.class, "level", org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()));
        var food = new Item();
        var builtBy = org.kylebeep.legacyconnector.util.LegacyCallers.class.getDeclaredField("BUILT_BY");
        builtBy.setAccessible(true);
        @SuppressWarnings("unchecked")
        var versions = (java.util.Map<Object, String>) builtBy.get(null);
        versions.put(food, version);
        try {
            game.getInventory().clearContent();
            var last = new net.minecraft.world.item.ItemStack(Items.COOKIE);
            game.getInventory().items.set(0, last);
            ItemStack view = Stacks1122.view(last);
            Allocated.set(view, ItemStack.class, "item", food);
            view.shrink(1); // ItemFood.onItemUseFinish of the game
            var inventory = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player);
            assertTrue(inventory.addItemStackToInventory(apples(2)));
            game.setItemInHand(InteractionHand.MAIN_HAND, Stacks1122.toModernLive(view));
            return game.getInventory().items.stream().filter(s -> s.is(Items.APPLE)).mapToInt(net.minecraft.world.item.ItemStack::getCount).sum();
        } finally {
            versions.remove(food);
        }
    }

    @Test
    void theBowlOfTheLastMealStays() throws Exception {
        assertEquals(2, bowlsAfterTheLastMeal("1.10.2"));
        assertEquals(2, bowlsAfterTheLastMeal("1.9.4"));
        assertEquals(2, bowlsAfterTheLastMeal("1.8.9"));
    }

    /** Since 1.11 the slot is free at once: what such a mod adds there is written over by what it returns, as it was. */
    @Test
    void sinceOneElevenTheSlotIsFreeAtOnce() throws Exception {
        assertEquals(0, bowlsAfterTheLastMeal("1.11.2"));
        assertEquals(0, bowlsAfterTheLastMeal("1.12.2"));
    }

    /** A 1.12.2 mod counts the stack down with {@code shrink}: there the slot is free at once, as it was. */
    @Test
    void aStackThatShrankToNothingFreesItsSlot() {
        var inventory = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player);
        player.getHeldItem(EnumHand.MAIN_HAND).shrink(4);
        assertEquals(0, inventory.getFirstEmptyStack());
    }

    private static ItemStack apples(int count) {
        return new ItemStack(Item.getByNameOrId("minecraft:apple"), count);
    }

    @Test
    void theHeldStackIsClickedWithAsItIs() {
        player.click = () -> inHand().shrink(1);
        click(player.getHeldItem(EnumHand.MAIN_HAND));
        assertSame(held, inHand());
        assertEquals(3, held.getCount());
    }

    /** An item hook hands the mod another object for the held stack than the slot does; what the click used up stays used up. */
    @Test
    void anotherObjectOfTheHeldStackIsTheHeldStack() {
        ItemStack hooks = Stacks1122.view(held);
        player.click = () -> inHand().shrink(1);
        click(hooks);
        assertSame(held, inHand());
        assertEquals(3, held.getCount());
        assertEquals(3, hooks.getCount());
    }

    @Test
    void anotherStackIsInTheHandForTheClickOnly() {
        ItemStack passed = apples(2);
        player.click = () -> {
            assertSame(Items.APPLE, inHand().getItem());
            inHand().shrink(1);
        };
        click(passed);
        assertSame(held, inHand());
        assertEquals(4, held.getCount());
        assertEquals(1, passed.getCount(), "the click took one of it");
    }

    /** A hosted mob writes the slots back when it was clicked: the hand answers a new object after that. */
    @Test
    void theHeldStackSurvivesAWriteBack() {
        ItemStack passed = apples(2);
        player.click = () -> {
            player.getHeldItem(EnumHand.MAIN_HAND).shrink(1);
            LiveStacks1122.flushAll();
        };
        click(passed);
        assertSame(held, inHand());
        assertEquals(1, passed.getCount());
    }

    @Test
    void aStackThatIsUsedUpLeavesTheHeldOne() {
        ItemStack passed = apples(1);
        player.click = () -> inHand().shrink(1);
        click(passed);
        assertSame(held, inHand());
        assertTrue(passed.isEmpty());
    }

    @Test
    void whatTheEntityPutInTheHandStays() {
        var given = new net.minecraft.world.item.ItemStack(Items.MILK_BUCKET);
        player.click = () -> game.setItemInHand(InteractionHand.MAIN_HAND, given);
        click(apples(1));
        assertSame(given, inHand());
    }

    private boolean give(int apples) {
        return legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player).addItemStackToInventory(apples(apples));
    }

    private int inventoryApples() {
        int n = 0;
        for (int i = 1; i < game.getInventory().items.size(); i++) if (game.getInventory().items.get(i).is(Items.APPLE)) n += game.getInventory().items.get(i).getCount();
        return n;
    }

    /** The stack passed was used up and the reward goes to the inventory: the held stack is still in its slot, as it was in 1.10.2. */
    @Test
    void aRewardGoesBesideTheHeldStack() {
        player.click = () -> {
            inHand().shrink(1);
            assertTrue(give(5));
        };
        click(new ItemStack(Item.getByNameOrId("minecraft:bucket"), 1));
        assertSame(held, inHand());
        assertEquals(4, held.getCount());
        assertEquals(5, inventoryApples());
    }

    @Test
    void aRewardForAnEmptyHandGoesBesideTheHeldStack() {
        player.click = () -> assertTrue(give(5));
        click(null);
        assertSame(held, inHand());
        assertEquals(5, inventoryApples());
    }

    /** One like the stack passed is the player's, not the caller's. */
    @Test
    void aRewardLikeThePassedStackIsNoPartOfIt() {
        ItemStack passed = apples(2);
        player.click = () -> assertTrue(give(5));
        click(passed);
        assertSame(held, inHand());
        assertEquals(2, passed.getCount());
        assertEquals(5, inventoryApples());
    }

    /** An empty hand is the first free slot: the reward is held after the click. */
    @Test
    void aRewardFillsAHandThatWasEmpty() {
        game.getInventory().items.set(0, net.minecraft.world.item.ItemStack.EMPTY);
        ItemStack passed = new ItemStack(Item.getByNameOrId("minecraft:bucket"), 2);
        player.click = () -> assertTrue(give(5));
        click(passed);
        assertSame(Items.APPLE, inHand().getItem());
        assertEquals(5, inHand().getCount());
        assertEquals(2, passed.getCount());
    }

    @Test
    void noStackIsAnEmptyHand() {
        player.click = () -> assertTrue(inHand().isEmpty());
        click(null);
        assertSame(held, inHand());
    }

    /** What the entity does to the stack through the player's hand: the stack passed takes it, the held one stays. */
    private void changed(Runnable change, java.util.function.Consumer<ItemStack> check) {
        ItemStack passed = new ItemStack(Item.getByNameOrId("minecraft:iron_sword"), 1);
        player.click = () -> {
            change.run();
            LiveStacks1122.flushAll();
        };
        click(passed);
        assertSame(held, inHand());
        assertEquals(4, held.getCount());
        assertTrue(held.getComponentsPatch().isEmpty(), "the held stack is as it was");
        check.accept(passed);
    }

    @Test
    void aWornStackIsThePassedOne() {
        changed(() -> player.getHeldItem(EnumHand.MAIN_HAND).setItemDamage(3), passed -> assertEquals(3, passed.getItemDamage()));
    }

    @Test
    void aTaggedStackIsThePassedOne() {
        changed(() -> {
            var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
            tag.setInteger("milked", 1);
            player.getHeldItem(EnumHand.MAIN_HAND).setTagCompound(tag);
        }, passed -> assertEquals(1, passed.getTagCompound().getInteger("milked")));
    }
}
