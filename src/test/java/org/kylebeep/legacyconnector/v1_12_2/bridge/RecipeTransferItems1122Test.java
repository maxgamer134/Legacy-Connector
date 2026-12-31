package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacySlot1122;

/** A recipe transfer never changes how many items there are, whatever slots the request names, and ordinary transfers still work in real menus. */
class RecipeTransferItems1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A player without a world: an inventory, and what was dropped. */
    static final class TestPlayer extends Player {
        List<ItemStack> dropped;
        boolean spectator;

        private TestPlayer(Level level, BlockPos pos, float yaw, GameProfile profile) {
            super(level, pos, yaw, profile);
        }

        @Override
        public boolean isSpectator() {
            return spectator;
        }

        @Override
        public boolean isCreative() {
            return false;
        }

        @Override
        public ItemEntity drop(ItemStack stack, boolean trace) {
            dropped.add(stack.copy());
            stack.setCount(0);
            return null;
        }
    }

    private static sun.misc.Unsafe unsafe() throws ReflectiveOperationException {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return (sun.misc.Unsafe) field.get(null);
    }

    @SuppressWarnings("deprecation")
    private static TestPlayer player() {
        try {
            var unsafe = unsafe();
            var player = (TestPlayer) unsafe.allocateInstance(TestPlayer.class);
            player.dropped = new ArrayList<>();
            unsafe.putObject(player, unsafe.objectFieldOffset(Player.class.getDeclaredField("inventory")), new Inventory(player));
            // a client-side level: the player's crafting grid does not look for recipes there
            var level = unsafe.allocateInstance(net.minecraft.server.level.ServerLevel.class);
            unsafe.putBoolean(level, unsafe.objectFieldOffset(Level.class.getDeclaredField("isClientSide")), true);
            unsafe.putObject(player, unsafe.objectFieldOffset(net.minecraft.world.entity.Entity.class.getDeclaredField("level")), level);
            return player;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** The items of the menu's containers, the player's inventory, the cursor and the ground, by item. */
    private static Map<String, Integer> count(TestPlayer player, AbstractContainerMenu menu) {
        Map<String, Integer> out = new TreeMap<>();
        var containers = java.util.Collections.<Container>newSetFromMap(new java.util.IdentityHashMap<>());
        if (player != null) containers.add(player.getInventory());
        for (Slot s : menu.slots) {
            if (s instanceof LegacySlot1122) add(out, s.getItem());
            else containers.add(s.container);
        }
        for (Container c : containers) for (int i = 0; i < c.getContainerSize(); i++) add(out, c.getItem(i));
        add(out, menu.getCarried());
        if (player != null) for (ItemStack s : player.dropped) add(out, s);
        return out;
    }

    private static void add(Map<String, Integer> out, ItemStack stack) {
        if (!stack.isEmpty()) out.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
    }

    private static List<Integer> range(int from, int to) {
        return IntStream.range(from, to).boxed().toList();
    }

    /** {@code map} names the slots of the container; the packet has the number of the input instead, its place among the crafting slots. */
    private static int run(TestPlayer player, AbstractContainerMenu menu, Map<Integer, Integer> map, List<Integer> grid, List<Integer> inventory, boolean max) {
        var before = count(player, menu);
        Map<Integer, Integer> inputs = new LinkedHashMap<>();
        map.forEach((slot, source) -> inputs.put(grid.indexOf(slot), source));
        assertFalse(inputs.containsKey(-1), "a slot that is not in the grid");
        int sets = RecipeTransfer1122.transfer(player, menu, new RecipeTransfer1122.Request(inputs, grid, inventory, max, true));
        assertEquals(before, count(player, menu), "the same items before and after");
        return sets;
    }

    // ------------------------------------------------------------------ ordinary transfers

    @Test
    void theCraftingTableIsFilledFromTheInventory() {
        var player = player();
        var menu = new CraftingMenu(1, player.getInventory());
        player.getInventory().setItem(9, new ItemStack(Items.OAK_PLANKS, 20));
        menu.getSlot(3).set(new ItemStack(Items.STICK, 5));
        assertEquals(10, run(player, menu, Map.of(1, 10, 2, 10), range(1, 10), range(10, 46), true));
        assertEquals(10, menu.getSlot(1).getItem().getCount());
        assertEquals(10, menu.getSlot(2).getItem().getCount());
        assertTrue(menu.getSlot(3).getItem().isEmpty());
        assertEquals(5, player.getInventory().countItem(Items.STICK));
        assertTrue(player.dropped.isEmpty());
    }

    @Test
    void thePlayersOwnGridIsFilledFromTheInventory() {
        var player = player();
        var menu = new InventoryMenu(player.getInventory(), true, player);
        player.getInventory().setItem(9, new ItemStack(Items.OAK_LOG, 3));
        assertEquals(1, run(player, menu, Map.of(1, 9), range(1, 5), range(9, 45), false));
        assertTrue(menu.getSlot(1).getItem().is(Items.OAK_LOG));
        assertEquals(2, player.getInventory().getItem(9).getCount());
    }

    @Test
    void theFurnaceInputIsFilledAndWhatDoesNotFitIsDropped() {
        var player = player();
        var menu = new FurnaceMenu(1, player.getInventory());
        for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.IRON_ORE, 64));
        menu.getSlot(0).set(new ItemStack(Items.GOLD_ORE, 7));
        assertEquals(1, run(player, menu, Map.of(0, 3), List.of(0), range(3, 39), false));
        assertTrue(menu.getSlot(0).getItem().is(Items.IRON_ORE));
        assertEquals(7, player.dropped.stream().mapToInt(ItemStack::getCount).sum());
    }

    @Test
    void theStackOnTheCursorStaysThere() {
        var player = player();
        var menu = new CraftingMenu(1, player.getInventory());
        player.getInventory().setItem(9, new ItemStack(Items.OAK_PLANKS, 2));
        menu.setCarried(new ItemStack(Items.DIAMOND, 3));
        assertEquals(1, run(player, menu, Map.of(1, 10), range(1, 10), range(10, 46), false));
        assertTrue(menu.getCarried().is(Items.DIAMOND) && menu.getCarried().getCount() == 3);
    }

    /** A 1.12.2 container: slots 0-8 a grid, 9 its result, 10-18 an inventory. */
    private static final class LegacyTable extends legacyconnector.v1_12_2.net.minecraft.inventory.Container {
        final legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic items = new legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic("t", false, 19);

        LegacyTable() {
            for (int i = 0; i < 19; i++) {
                addSlotToContainer(i == 9 ? new legacyconnector.v1_12_2.net.minecraft.inventory.SlotCrafting(null, null, items, i, 0, 0)
                        : new legacyconnector.v1_12_2.net.minecraft.inventory.Slot(items, i, 0, 0));
            }
        }

        @Override
        public boolean canInteractWith(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
            return true;
        }
    }

    private static LegacyMenu1122 legacyMenu() {
        return new LegacyMenu1122(null, 1, new Inventory(null), new LegacyTable(), null);
    }

    @Test
    void aLegacyContainerIsFilledAndItsResultSlotIsLeftAlone() {
        var menu = legacyMenu();
        menu.getSlot(10).set(new ItemStack(Items.OAK_PLANKS, 8));
        menu.getSlot(9).set(new ItemStack(Items.CRAFTING_TABLE));
        assertTrue(RecipeTransfer1122.accepts(menu));
        assertEquals(4, run(null, menu, Map.of(0, 10, 1, 10), range(0, 9), range(10, 19), true));
        assertEquals(4, menu.getSlot(0).getItem().getCount());
        assertEquals(4, menu.getSlot(1).getItem().getCount());
        assertEquals(0, run(null, menu, Map.of(0, 0), range(0, 10), range(10, 19), false));
        assertEquals(0, run(null, menu, Map.of(2, 9), range(0, 9), range(9, 19), false));
        assertTrue(menu.getSlot(9).getItem().is(Items.CRAFTING_TABLE));
    }

    // ------------------------------------------------------------------ refused requests

    @Test
    void onlyLegacyContainersAndTheMenusJei4FilledTakeATransfer() {
        var player = player();
        assertFalse(RecipeTransfer1122.accepts(null));
        assertFalse(RecipeTransfer1122.accepts(net.minecraft.world.inventory.ChestMenu.threeRows(1, player.getInventory())));
        assertFalse(RecipeTransfer1122.accepts(clickedByTheMod(new SimpleContainer(3), new SimpleContainer(9))));
        assertTrue(RecipeTransfer1122.accepts(new InventoryMenu(player.getInventory(), true, player)));
        assertTrue(RecipeTransfer1122.accepts(new CraftingMenu(1, player.getInventory())));
        assertTrue(RecipeTransfer1122.accepts(new FurnaceMenu(1, player.getInventory())));
    }

    @Test
    void aResultSlotIsNeitherEmptiedNorASource() {
        var player = player();
        var crafting = new CraftingMenu(1, player.getInventory());
        crafting.getSlot(1).set(new ItemStack(Items.OAK_LOG, 1));
        crafting.getSlot(0).set(new ItemStack(Items.OAK_PLANKS, 4));
        assertEquals(0, run(player, crafting, Map.of(0, 0), List.of(0), range(10, 46), false));
        assertEquals(0, run(player, crafting, Map.of(2, 0), range(1, 10), List.of(0, 10), false));
        assertEquals(4, crafting.getSlot(0).getItem().getCount());
        assertEquals(1, crafting.getSlot(1).getItem().getCount());
        var furnace = new FurnaceMenu(1, player.getInventory());
        furnace.getSlot(2).set(new ItemStack(Items.IRON_INGOT, 9));
        assertEquals(0, run(player, furnace, Map.of(2, 2), List.of(2), range(3, 39), false));
        assertEquals(9, furnace.getSlot(2).getItem().getCount());
    }

    @Test
    void slotsNamedTwiceOrInBothListsAreRefused() {
        var player = player();
        var menu = new CraftingMenu(1, player.getInventory());
        player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 6));
        menu.getSlot(1).set(new ItemStack(Items.STICK, 5));
        assertEquals(0, run(player, menu, Map.of(1, 10), List.of(1, 1, 2), range(10, 46), false));
        assertEquals(0, run(player, menu, Map.of(1, 10), range(1, 10), List.of(10, 10), false));
        assertEquals(0, run(player, menu, Map.of(1, 10), List.of(1, 10), List.of(10, 11), false));
        assertEquals(6, player.getInventory().getItem(9).getCount());
    }

    @Test
    void aSpectatorMovesNothing() {
        var player = player();
        player.spectator = true;
        var menu = new CraftingMenu(1, player.getInventory());
        player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 6));
        assertEquals(0, run(player, menu, Map.of(1, 10), range(1, 10), range(10, 46), false));
        assertEquals(6, player.getInventory().getItem(9).getCount());
    }

    @Test
    void aSlotThePlayerMayNotEmptyOrThatShowsAnItemIsRefused() {
        var player = player();
        var shown = new SimpleContainer(new ItemStack(Items.DIAMOND_BLOCK, 64), new ItemStack(Items.DIAMOND, 64));
        var menu = new CraftingMenu(1, player.getInventory()) {
            {
                addSlot(new Slot(shown, 0, 0, 0) {
                    @Override
                    public boolean mayPickup(Player p) {
                        return false;
                    }
                });
                addSlot(new Slot(shown, 1, 0, 0) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return false;
                    }
                });
            }
        };
        for (int shownSlot : List.of(46, 47)) {
            assertEquals(0, run(player, menu, Map.of(shownSlot, shownSlot), List.of(shownSlot), range(10, 46), false));
            assertEquals(0, run(player, menu, Map.of(1, shownSlot), range(1, 10), List.of(10, shownSlot), false));
        }
        assertEquals(64, shown.getItem(0).getCount());
        assertEquals(64, shown.getItem(1).getCount());
    }

    /** Two slots over one place (a container that lists its inventory twice). */
    @Test
    void twoSlotsOfOnePlaceGiveItsItemsOnce() {
        var player = player();
        var menu = new CraftingMenu(1, player.getInventory()) {
            {
                addSlot(new Slot(player.getInventory(), 9, 0, 0));
            }
        };
        player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 1));
        run(player, menu, Map.of(1, 10, 2, 46), range(1, 10), List.of(10, 46), false);
        assertEquals(Map.of("minecraft:diamond", 1), count(player, menu));
    }

    /** A container that handles clicks itself: a click on a grid slot only sets or clears the item it shows. */
    private static AbstractContainerMenu clickedByTheMod(SimpleContainer shown, SimpleContainer inventory) {
        return new AbstractContainerMenu(null, 0) {
            {
                for (int i = 0; i < 3; i++) addSlot(new Slot(shown, i, 0, 0));
                for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, 0, 0));
            }

            @Override
            public void clicked(int slot, int button, ClickType type, Player player) {
                Slot s = getSlot(slot);
                if (slot < 3) {
                    s.set(getCarried().isEmpty() ? ItemStack.EMPTY : getCarried().copyWithCount(1));
                } else if (getCarried().isEmpty()) {
                    setCarried(s.safeTake(64, 64, player));
                } else {
                    setCarried(s.safeInsert(getCarried()));
                }
            }

            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
    }

    @Test
    void aContainerThatHandlesClicksItselfDecidesWhatASlotGives() {
        var shown = new SimpleContainer(new ItemStack(Items.DIAMOND, 1), ItemStack.EMPTY, ItemStack.EMPTY);
        var inventory = new SimpleContainer(9);
        inventory.setItem(0, new ItemStack(Items.OAK_PLANKS, 5));
        var menu = clickedByTheMod(shown, inventory);
        var request = new RecipeTransfer1122.Request(Map.of(1, 3), range(0, 3), range(3, 12), false, true);
        assertEquals(1, RecipeTransfer1122.transfer(player(), menu, request, true));
        assertEquals(0, inventory.countItem(Items.DIAMOND), "the shown item was never the player's");
        assertEquals(5, inventory.countItem(Items.OAK_PLANKS));
        assertTrue(shown.getItem(0).isEmpty());
        assertTrue(shown.getItem(1).is(Items.OAK_PLANKS));
    }

    // ------------------------------------------------------------------ any request

    private static List<Item> items() {
        return List.of(Items.OAK_PLANKS, Items.STICK, Items.DIAMOND, Items.IRON_PICKAXE, Items.ENDER_PEARL);
    }

    private static List<Integer> some(Random random, int size) {
        List<Integer> out = new ArrayList<>();
        int n = random.nextInt(size);
        for (int i = 0; i < n; i++) out.add(random.nextInt(size));
        if (random.nextInt(4) != 0) return new ArrayList<>(new java.util.LinkedHashSet<>(out));
        return out;
    }

    private static void anyRequest(TestPlayer player, AbstractContainerMenu menu, Random random) {
        for (Slot s : menu.slots) {
            // armour, fuel and other slots with their own rules stay empty
            Item item = items().get(random.nextInt(items().size()));
            ItemStack stack = new ItemStack(item);
            stack.setCount(1 + random.nextInt(stack.getMaxStackSize()));
            if (random.nextBoolean() && (s.mayPlace(stack) || s instanceof net.minecraft.world.inventory.ResultSlot)) s.set(stack);
        }
        int moved = 0;
        for (int round = 0; round < 40; round++) {
            List<Integer> grid = some(random, menu.slots.size()), inventory = some(random, menu.slots.size());
            if (random.nextInt(3) != 0) {
                inventory.removeAll(grid);
                grid.removeIf(i -> !menu.getSlot(i).mayPlace(new ItemStack(Items.STICK)));
            }
            Map<Integer, Integer> map = new LinkedHashMap<>();
            List<Integer> filled = new ArrayList<>(grid);
            filled.addAll(inventory);
            filled.removeIf(i -> menu.getSlot(i).getItem().isEmpty());
            if (!grid.isEmpty() && !filled.isEmpty()) {
                for (int i = random.nextInt(4); i >= 0; i--) map.put(random.nextInt(grid.size()), filled.get(random.nextInt(filled.size())));
            }
            var before = count(player, menu);
            var request = new RecipeTransfer1122.Request(map, grid, inventory, random.nextBoolean(), random.nextBoolean());
            if (RecipeTransfer1122.transfer(player, menu, request) > 0) moved++;
            assertEquals(before, count(player, menu), () -> "items changed by " + request);
        }
        assertTrue(moved > 0, "the requests moved something");
    }

    @Test
    void noRequestChangesHowManyItemsThereAre() {
        Random random = new Random(1122);
        for (int i = 0; i < 25; i++) {
            var a = player();
            anyRequest(a, new CraftingMenu(1, a.getInventory()), random);
            var b = player();
            anyRequest(b, new InventoryMenu(b.getInventory(), true, b), random);
            var c = player();
            anyRequest(c, new FurnaceMenu(1, c.getInventory()), random);
        }
    }
}
