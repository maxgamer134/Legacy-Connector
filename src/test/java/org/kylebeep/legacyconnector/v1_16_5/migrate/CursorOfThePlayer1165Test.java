package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Up to 1.16.5 the stack on the cursor was the player's, whichever menu a mod clicked. */
class CursorOfThePlayer1165Test {
    private static final class Menu extends AbstractContainerMenu {
        Menu() {
            super(null, 0);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    @Test
    void aClickOnAnotherMenuUsesTheSameCursor() throws Exception {
        GameForTests.boot();
        Player player = Allocated.of(net.minecraft.server.level.ServerPlayer.class);
        Inventory inventory = new Inventory(player);
        Menu open = new Menu();
        Menu inner = new Menu();
        player.containerMenu = open;
        Misc1165.setCarried(inventory, new ItemStack(Items.PAPER, 3));
        Misc1165.lend(inner, open, player, () -> {
            assertEquals(3, inner.getCarried().getCount());
            assertSame(inner.getCarried(), Misc1165.getCarried(inventory));
            Misc1165.setCarried(inventory, new ItemStack(Items.DIRT, 5));
        });
        assertTrue(Misc1165.getCarried(inventory).is(Items.DIRT));
        assertSame(open.getCarried(), Misc1165.getCarried(inventory));
        assertTrue(inner.getCarried().isEmpty(), "the stack is in one place only");
        assertThrows(IllegalStateException.class, () -> Misc1165.lend(inner, open, player, () -> {
            throw new IllegalStateException();
        }));
        assertEquals(5, Misc1165.getCarried(inventory).getCount());
    }

    /** The creative screen's menu has no cursor of its own: it passes it on to the inventory's. */
    private static final class Shared extends AbstractContainerMenu {
        private final AbstractContainerMenu real;

        Shared(AbstractContainerMenu real) {
            super(null, 0);
            this.real = real;
        }

        @Override
        public ItemStack getCarried() {
            return real.getCarried();
        }

        @Override
        public void setCarried(ItemStack stack) {
            real.setCarried(stack);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    @Test
    void twoMenusOfOneCursorLoseNothing() throws Exception {
        GameForTests.boot();
        Player player = Allocated.of(net.minecraft.server.level.ServerPlayer.class);
        Menu real = new Menu();
        Shared shared = new Shared(real);
        for (boolean sharedIsOpen : new boolean[] {true, false}) {
            AbstractContainerMenu open = sharedIsOpen ? shared : real;
            AbstractContainerMenu clicked = sharedIsOpen ? real : shared;
            player.containerMenu = open;
            open.setCarried(new ItemStack(Items.PAPER, 3));
            Misc1165.lend(clicked, open, player, () -> assertEquals(3, clicked.getCarried().getCount()));
            assertEquals(3, open.getCarried().getCount());
            Misc1165.lend(clicked, open, player, () -> clicked.setCarried(new ItemStack(Items.DIRT, 5)));
            assertEquals(5, open.getCarried().getCount());
            Misc1165.lend(clicked, open, player, () -> clicked.setCarried(ItemStack.EMPTY));
            assertTrue(open.getCarried().isEmpty());
        }
    }

    @Test
    void theStackGoesAlongWhenAModPutsAnotherMenu() throws Exception {
        GameForTests.boot();
        Player player = Allocated.of(net.minecraft.server.level.ServerPlayer.class);
        Inventory inventory = new Inventory(player);
        Menu open = new Menu();
        Menu other = new Menu();
        player.containerMenu = open;
        Misc1165.setCarried(inventory, new ItemStack(Items.PAPER, 3));
        Misc1165.putMenu(player, other);
        assertSame(other, player.containerMenu);
        assertEquals(3, Misc1165.getCarried(inventory).getCount());
        assertTrue(open.getCarried().isEmpty());
        Misc1165.setCarried(inventory, new ItemStack(Items.DIRT));
        Misc1165.putMenu(player, open);
        assertTrue(Misc1165.getCarried(inventory).is(Items.DIRT));
        assertTrue(other.getCarried().isEmpty());
        Misc1165.putMenu(player, new Shared(open));
        assertTrue(Misc1165.getCarried(inventory).is(Items.DIRT), "the creative screen's menu passes its cursor on");
    }

    /** A server level that knows one part and no entity. */
    private static final class Parts extends net.minecraft.server.level.ServerLevel {
        net.minecraft.world.entity.Entity part;

        private Parts() {
            super(null, null, null, null, null, null, null, false, 0, null, false, null);
        }

        @Override
        public net.minecraft.world.entity.Entity getEntity(int id) {
            return null;
        }

        @Override
        public net.minecraft.world.entity.Entity getEntityOrPart(int id) {
            return id == 7 ? part : null;
        }
    }

    @Test
    void aPartIsFoundByItsId() throws Exception {
        GameForTests.boot();
        Parts level = Allocated.of(Parts.class);
        level.part = Allocated.of(net.minecraft.world.entity.item.ItemEntity.class);
        assertSame(level.part, Misc1165.entityOrPart(level, 7));
        org.junit.jupiter.api.Assertions.assertNull(Misc1165.entityOrPart(level, 8));
    }

    /** An inventory that notes what is put back into it. */
    private static final class Bag extends Inventory {
        final java.util.List<ItemStack> back = new java.util.ArrayList<>();

        Bag(Player player) throws Exception {
            super(player);
            Allocated.set(player, Player.class, "inventory", this);
        }

        @Override
        public void placeItemBackInInventory(ItemStack stack) {
            back.add(stack);
        }
    }

    @Test
    void aStackTheOtherMenuStillHeldGoesToTheInventory() throws Exception {
        GameForTests.boot();
        Player player = Allocated.of(net.minecraft.server.level.ServerPlayer.class);
        Bag bag = new Bag(player);
        Menu open = new Menu();
        Menu inventoryMenu = new Menu();
        player.containerMenu = open;
        open.setCarried(new ItemStack(Items.PAPER, 3));
        inventoryMenu.setCarried(new ItemStack(Items.DIRT, 5));
        Misc1165.putMenu(player, inventoryMenu);
        assertTrue(inventoryMenu.getCarried().is(Items.PAPER));
        assertEquals(1, bag.back.size());
        assertTrue(bag.back.get(0).is(Items.DIRT) && bag.back.get(0).getCount() == 5);
        // one cursor of two menus: nothing else was on it
        Misc1165.putMenu(player, new Shared(inventoryMenu));
        assertEquals(3, player.containerMenu.getCarried().getCount());
        assertEquals(1, bag.back.size());
    }

    @Test
    void aClickThatOpensAnotherMenuLeavesTheStackOnThatOne() throws Exception {
        GameForTests.boot();
        Player player = Allocated.of(net.minecraft.server.level.ServerPlayer.class);
        Bag bag = new Bag(player);
        Menu open = new Menu();
        Menu inner = new Menu();
        Menu next = new Menu();
        player.containerMenu = open;
        open.setCarried(new ItemStack(Items.PAPER, 3));
        Misc1165.lend(inner, open, player, () -> player.containerMenu = next);
        assertEquals(3, next.getCarried().getCount());
        assertTrue(open.getCarried().isEmpty() && inner.getCarried().isEmpty());
        // a click within a click: the stack comes back to the menu that is being clicked
        Misc1165.lend(inner, next, player, () -> {
            Misc1165.lend(open, inner, player, () -> assertEquals(3, open.getCarried().getCount()));
            assertEquals(3, inner.getCarried().getCount());
        });
        assertEquals(3, next.getCarried().getCount());
        // the next one shares the clicked one's cursor, which held a stack of its own
        inner.setCarried(new ItemStack(Items.DIRT, 5));
        Misc1165.lend(inner, next, player, () -> player.containerMenu = new Shared(inner));
        assertEquals(3, player.containerMenu.getCarried().getCount());
        assertEquals(1, bag.back.size());
        assertTrue(bag.back.get(0).is(Items.DIRT));
    }
}
