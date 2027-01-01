package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge item methods 1.21.1 lacks, found by their signature on a hosted item: the per-slot inventory tick and the default tooltip hide flags. */
class ForgeItemMethods1201Test {
    private static Item both;

    public static class BothTicks extends Item {
        static int slot = -1;
        static int armorTicks;

        BothTicks() {
            super(new Properties());
        }

        @Override
        public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {}

        public void onInventoryTick(ItemStack stack, Level level, Player player, int slot, int selected) {
            BothTicks.slot = slot;
        }

        public void onArmorTick(ItemStack stack, Level level, Player player) {
            armorTicks++;
        }

        public int getDefaultTooltipHideFlags(ItemStack stack) {
            return 2 | 4;
        }
    }

    /** Ticks the game's way only, and says what it was given. */
    public static class Ticks extends Item {
        static final java.util.List<String> seen = new java.util.ArrayList<>();

        Ticks() {
            super(new Properties());
        }

        @Override
        public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
            seen.add(slot + (selected ? " held" : ""));
        }
    }

    /** Overrides {@code onInventoryTick} and calls super between two things of its own. */
    public static class Passing extends Ticks {
        public void onInventoryTick(ItemStack stack, Level level, Player player, int slot, int selected) {
            seen.add("before " + slot);
            InventoryTicks1201.superOnInventoryTick(this, stack, level, player, slot, selected);
            seen.add("after");
        }
    }

    /** Overrides {@code onInventoryTick} without super. */
    public static class Silent extends Ticks {
        public void onInventoryTick(ItemStack stack, Level level, Player player, int slot, int selected) {
            seen.add("own " + slot + " " + selected);
        }
    }

    public static class WornOnly extends Item {
        static int ticks;

        WornOnly() {
            super(new Properties());
        }

        @Override
        public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {}

        public void onArmorTick(ItemStack stack, Level level, Player player) {
            ticks++;
        }
    }

    private static Item ticks, passing, silent, worn, first, late;

    private static org.kylebeep.legacyconnector.util.OpenItemRegistry items;
    private static java.util.function.Predicate<Class<?>> hosted;

    /** The other tests of this JVM share the registry. */
    @org.junit.jupiter.api.AfterAll
    static void restore() throws Exception {
        ShareTags1201.hosted = hosted;
        items.restore();
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        items = org.kylebeep.legacyconnector.util.OpenItemRegistry.open();
        hosted = ShareTags1201.hosted;
        MigrateContext.remember(net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.of(BuiltInRegistries.ITEM.asLookup(),
                BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup())));
        ShareTags1201.hosted = c -> c.getEnclosingClass() == ForgeItemMethods1201Test.class;
        both = new BothTicks();
        ticks = new Ticks();
        passing = new Passing();
        silent = new Silent();
        worn = new WornOnly();
        first = new WornFirst();
        late = new WornLate();
    }

    /** {@code Inventory.tick} as the mixin has it: each stack that is there, then the end of the method. */
    private static void tick(Player player) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && !InventoryTicks1201.ownTick(inventory, stack, player.level(), slot)) {
                stack.inventoryTick(player.level(), player, slot, inventory.selected == slot);
            }
        }
        InventoryTicks1201.afterTick(inventory);
    }

    /** A worn piece that says when it was ticked; {@link WornLate} is the same from a mod for 1.19.2. */
    public static class WornFirst extends Ticks {
        public void onArmorTick(ItemStack stack, Level level, Player player) {
            seen.add("armour");
        }
    }

    public static class WornLate extends WornFirst {}

    /** 1.20.1 ticked a worn piece's armour just before the piece itself; up to 1.19.2 that came after everything carried. Once per tick in both. */
    @Test
    void theArmourTickHasItsOldPlaceInTheInventorysTick() throws ReflectiveOperationException {
        var player = org.kylebeep.legacyconnector.AServerPlayer.source(org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()));
        var before = InventoryTicks1201.writtenFor;
        InventoryTicks1201.writtenFor = c -> c == WornLate.class ? "1.19.2" : "";
        try {
            for (Item piece : new Item[] {first, late}) {
                Ticks.seen.clear();
                player.getInventory().setItem(37, new ItemStack(piece));
                player.getInventory().setItem(40, new ItemStack(ticks));
                tick(player);
                assertEquals(piece == first ? java.util.List.of("armour", "37", "40") : java.util.List.of("37", "40", "armour"), Ticks.seen);
            }
        } finally {
            InventoryTicks1201.writtenFor = before;
        }
    }

    /** Forge's armour tick: once a tick for a worn piece, also of a class with an inventoryTick of its own, and not for a carried one. */
    @Test
    void wornPiecesGetTheirArmourTick() throws ReflectiveOperationException {
        GameForTests.living();
        var player = org.kylebeep.legacyconnector.AServerPlayer.source(org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()));
        player.getInventory().setItem(4, new ItemStack(worn));
        player.getInventory().setItem(40, new ItemStack(worn));
        tick(player);
        assertEquals(0, WornOnly.ticks);
        for (int slot = 36; slot < 40; slot++) player.getInventory().setItem(slot, new ItemStack(worn));
        tick(player);
        assertEquals(4, WornOnly.ticks);
        // an own onInventoryTick took the place of Forge's default, which asked onArmorTick; its super call is that default
        player.getInventory().setItem(38, new ItemStack(both));
        tick(player);
        assertEquals(7, WornOnly.ticks);
        assertEquals(0, BothTicks.armorTicks);
        InventoryTicks1201.superOnInventoryTick(both, player.getInventory().getItem(38), player.level(), player, 38, 0);
        assertEquals(1, BothTicks.armorTicks);
        InventoryTicks1201.superOnInventoryTick(both, player.getInventory().getItem(38), player.level(), player, 3, 0);
        assertEquals(1, BothTicks.armorTicks);
        InventoryTicks1201.onArmorTick(new ItemStack(worn), player.level(), player);
        assertEquals(8, WornOnly.ticks);
    }

    @Test
    void anItemThatTicksBothWaysHasItsSlotTick() {
        InventoryTicks1201.onInventoryTick(both, new ItemStack(both), null, null, 40, 0);
        assertEquals(40, BothTicks.slot);
    }

    private static net.minecraft.world.entity.player.Inventory inventory() throws ReflectiveOperationException {
        Ticks.seen.clear();
        var inventory = org.kylebeep.legacyconnector.AServerPlayer.source(org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of())).getInventory();
        inventory.selected = 2;
        return inventory;
    }

    /** Forge's Inventory.tick only asked onInventoryTick, whose default ticks the stack: without super there is no inventoryTick and no onArmorTick. */
    @Test
    void anOverrideWithoutSuperIsTheWholeTick() throws ReflectiveOperationException {
        var inventory = inventory();
        ItemStack stack = new ItemStack(silent);
        inventory.armor.set(2, stack);
        assertTrue(InventoryTicks1201.ownTick(inventory, stack, null, 38));
        assertEquals(java.util.List.of("own 38 2"), Ticks.seen);
    }

    @Test
    void superTicksTheStackWhereItIsCalled() throws ReflectiveOperationException {
        var inventory = inventory();
        ItemStack stack = new ItemStack(passing);
        inventory.armor.set(2, stack);
        assertTrue(InventoryTicks1201.ownTick(inventory, stack, null, 38));
        // 1.21.1's number: a translated class turns it back at the start of its method (core.CompartmentSlots)
        assertEquals(java.util.List.of("before 38", "38", "after"), Ticks.seen);
        Ticks.seen.clear();
        assertTrue(InventoryTicks1201.ownTick(inventory, stack, null, 40));
        assertEquals(java.util.List.of("before 40", "40", "after"), Ticks.seen);
    }

    @Test
    void anItemWithoutAnOverrideIsLeftToTheGame() throws ReflectiveOperationException {
        var inventory = inventory();
        assertFalse(InventoryTicks1201.ownTick(inventory, new ItemStack(ticks), null, 5));
        assertFalse(InventoryTicks1201.ownTick(inventory, new ItemStack(net.minecraft.world.item.Items.STICK), null, 5));
        assertEquals(java.util.List.of(), Ticks.seen);
        // a mod's own call of the method on such an item is Forge's default
        InventoryTicks1201.onInventoryTick(ticks, new ItemStack(ticks), null, inventory.player, 37, 0);
        assertEquals(java.util.List.of("37"), Ticks.seen);
    }

    @Test
    void theDefaultHidesItsPartsUntilTheStackHasItsOwnFlags() {
        ItemStack stack = new ItemStack(both);
        assertTrue(TooltipHideFlags1201.hides(stack, TooltipHideFlags1201.MODIFIERS));
        assertTrue(TooltipHideFlags1201.hides(stack, DataComponents.UNBREAKABLE));
        assertFalse(TooltipHideFlags1201.hides(stack, DataComponents.ENCHANTMENTS));
        CompoundTag own = new CompoundTag();
        own.putInt("HideFlags", 1);
        ItemStackNbt.setTag(stack, own);
        assertFalse(TooltipHideFlags1201.hides(stack, TooltipHideFlags1201.MODIFIERS));
        assertFalse(TooltipHideFlags1201.hides(new ItemStack(net.minecraft.world.item.Items.STICK), TooltipHideFlags1201.MODIFIERS));
    }
}
