package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler;
import legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandler;
import legacyconnector.v1_12_2.net.minecraftforge.items.ItemStackHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** The slots a player shows by side, as in the EntityPlayer of Forge 1.9 to 1.12.2 (#928: worn wings were looked for at a side and never found). */
class PlayerSlotsBySide1122Test {
    private static final EnumFacing[] AROUND = {EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST};

    private ServerPlayer modern;
    private EntityPlayerMP player;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
    }

    @BeforeEach
    void player() throws ReflectiveOperationException {
        modern = AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
        player = new EntityPlayerMP(modern);
    }

    private IItemHandler from(EnumFacing side) {
        return player.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side);
    }

    private static ItemStack stack(Item item, int count) {
        return Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(item, count));
    }

    private static Item in(IItemHandler handler, int slot) {
        return Stacks1122.toModern(handler.getStackInSlot(slot)).getItem();
    }

    /** What the game itself holds in the slot (0-35 main, 36-39 armour from the boots up, 40 off hand). */
    private String held(int slot) {
        LiveStacks1122.flushAll();
        return modern.getInventory().getItem(slot).toString();
    }

    /** Puts the stack in and answers how many were left over. */
    private int left(EnumFacing side, int slot, Item item, int count) {
        return from(side).insertItem(slot, stack(item, count), false).getCount();
    }

    @Test
    void everySideShowsItsSlots() {
        var inventory = modern.getInventory();
        inventory.setItem(7, new net.minecraft.world.item.ItemStack(Items.APPLE));
        inventory.setItem(36, new net.minecraft.world.item.ItemStack(Items.IRON_BOOTS));
        inventory.setItem(38, new net.minecraft.world.item.ItemStack(Items.ELYTRA));
        inventory.setItem(40, new net.minecraft.world.item.ItemStack(Items.TORCH));
        for (var side : AROUND) {
            assertEquals(5, from(side).getSlots(), side + "");
            assertEquals(Items.IRON_BOOTS, in(from(side), 0));
            assertEquals(Items.ELYTRA, in(from(side), 2), "the chest, as its slot is numbered");
            assertEquals(Items.TORCH, in(from(side), 4));
        }
        for (var side : new EnumFacing[] {EnumFacing.UP, EnumFacing.DOWN}) {
            assertEquals(36, from(side).getSlots(), side + "");
            assertEquals(Items.APPLE, in(from(side), 7));
            assertTrue(from(side).getStackInSlot(38).isEmpty(), "nothing worn is reached from " + side);
        }
        assertEquals(41, from(null).getSlots());
        assertEquals(Items.APPLE, in(from(null), 7));
        assertEquals(Items.ELYTRA, in(from(null), 38));
        assertEquals(Items.TORCH, in(from(null), 40));
    }

    @Test
    void whatIsPutInBySideLandsInItsSlot() {
        assertEquals(0, left(EnumFacing.UP, 2, Items.DIAMOND, 5));
        assertEquals("5 minecraft:diamond", held(2));
        assertEquals(0, left(EnumFacing.NORTH, 2, Items.IRON_CHESTPLATE, 1));
        assertEquals("1 minecraft:iron_chestplate", held(38));
        assertEquals("5 minecraft:diamond", held(2));
        assertEquals(0, left(EnumFacing.EAST, 4, Items.TORCH, 3));
        assertEquals("3 minecraft:torch", held(40));
        assertEquals(0, left(null, 36, Items.IRON_BOOTS, 1));
        assertEquals("1 minecraft:iron_boots", held(36));
    }

    @Test
    void armourSlotsTakeOnlyWhatFits() {
        assertEquals(1, left(EnumFacing.NORTH, 2, Items.DIAMOND, 1), "no armour");
        assertEquals(1, left(EnumFacing.NORTH, 2, Items.IRON_HELMET, 1), "armour for another place");
        assertEquals(1, left(null, 38, Items.DIAMOND, 1), "the same slot without a side");
        assertEquals("0 minecraft:air", held(38));
        assertEquals(1, left(EnumFacing.UP, 38, Items.IRON_CHESTPLATE, 1), "above ends at 36 slots");
        assertEquals("0 minecraft:air", held(38));
    }

    @Test
    void aSideGivesTheSameHandlerEveryTime() {
        var around = from(EnumFacing.NORTH);
        var main = from(EnumFacing.UP);
        var all = from(null);
        for (var side : EnumFacing.values()) {
            assertTrue(player.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side), side + "");
            assertSame(side.getAxis().isVertical() ? main : around, from(side), side + "");
        }
        assertTrue(player.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
        assertSame(all, from(null));
        assertNotSame(main, around);
    }

    @Test
    void aReplacedInventoryLeavesTheHandlersOnTheFirst() {
        modern.getInventory().setItem(7, new net.minecraft.world.item.ItemStack(Items.APPLE));
        EntityPlayer.mcc$set$inventory(player, new InventoryPlayer(null));
        assertEquals(Items.APPLE, in(from(EnumFacing.UP), 7));
    }

    /** Forge asks the player's own slots before what mods attached. */
    @Test
    void anAttachedHandlerDoesNotTakeTheirPlace() throws ReflectiveOperationException {
        var attached = new ItemStackHandler(3);
        Allocated.set(player, Entity.class, "mcc$caps", new java.util.LinkedHashMap<>(Map.of(new ResourceLocation("lctest", "bag"), new ICapabilityProvider() {
            @Override
            public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
                return true;
            }

            @Override
            @SuppressWarnings("unchecked")
            public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
                return (T) attached;
            }
        })));
        assertEquals(36, from(EnumFacing.UP).getSlots());
        assertEquals(41, from(null).getSlots());
    }

    /** Forge's main slots tell the open container at once when something went in. */
    @Test
    void theOpenContainerIsToldOfWhatWentIn() throws ReflectiveOperationException {
        int[] told = {0};
        Allocated.set(player, EntityPlayerMP.class, "mcc$unhostedContainer", new Container() {
            @Override
            public void detectAndSendChanges() {
                told[0]++;
            }

            @Override
            public boolean canInteractWith(EntityPlayer who) {
                return true;
            }
        });
        left(EnumFacing.UP, 0, Items.DIAMOND, 1);
        assertEquals(1, told[0]);
        left(EnumFacing.UP, 0, Items.STICK, 1);
        assertEquals(1, told[0], "nothing went in");
        left(EnumFacing.NORTH, 4, Items.STICK, 1);
        assertEquals(1, told[0], "the off hand's handler tells nobody");
    }
}
