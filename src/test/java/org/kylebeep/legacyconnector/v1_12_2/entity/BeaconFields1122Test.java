package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerBeacon;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBeacon;
import net.minecraft.world.inventory.BeaconMenu;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's beacon screen over a mod's own beacon: its choice reaches the beacon as 1.12.2's effect number and is shown as the modern one. */
class BeaconFields1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aChoiceGoesBothWays() {
        var beacon = new TileEntityBeacon();
        beacon.setField(0, 4);
        var fields = new PlayerGuis1122.BeaconFields(beacon);
        assertEquals(4, fields.get(0));
        assertEquals(0, fields.get(1));
        int haste = BeaconMenu.encodeEffect(net.minecraft.world.effect.MobEffects.HASTE);
        fields.set(1, haste);
        assertEquals(Potion.getIdFromPotion(MobEffects.HASTE), beacon.getField(1));
        assertEquals(haste, fields.get(1));
        fields.set(1, 0);
        assertEquals(0, fields.get(1));
    }

    private static TileEntityBeacon beacon() {
        var beacon = new TileEntityBeacon() {
            @Override
            public void markDirty() {
            }
        };
        beacon.setField(0, 4);
        return beacon;
    }

    private static BeaconMenu window(TileEntityBeacon beacon) {
        return new PlayerGuis1122.OwnBeacon(3, new net.minecraft.world.entity.player.Inventory(null), beacon, null, net.minecraft.world.inventory.ContainerLevelAccess.NULL);
    }

    /** What a pipe put into the beacon is seen in its window and pays. */
    @Test
    void thePaymentLiesInTheBeacon() {
        var beacon = beacon();
        var menu = window(beacon);
        assertEquals(37, menu.slots.size());
        assertFalse(menu.hasPayment());
        menu.updateEffects(Optional.of(net.minecraft.world.effect.MobEffects.HASTE), Optional.empty());
        assertEquals(0, new PlayerGuis1122.BeaconFields(beacon).get(1), "nothing paid");

        beacon.setInventorySlotContents(0, new ItemStack(Items.IRON_INGOT));
        assertTrue(menu.getSlot(0).getItem().is(net.minecraft.world.item.Items.IRON_INGOT));
        assertTrue(menu.hasPayment());
        menu.updateEffects(Optional.of(net.minecraft.world.effect.MobEffects.HASTE), Optional.of(net.minecraft.world.effect.MobEffects.REGENERATION));
        assertEquals(Potion.getIdFromPotion(MobEffects.HASTE), beacon.getField(1));
        assertEquals(Potion.getIdFromPotion(MobEffects.REGENERATION), beacon.getField(2));
        assertTrue(beacon.getStackInSlot(0).isEmpty());
    }

    @Test
    void aShiftClickPaysOneOfAStack() {
        var beacon = beacon();
        var menu = window(beacon);
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 5);
        menu.getSlot(1).set(stack);
        menu.quickMoveStack(null, 1);
        assertEquals(1, beacon.getStackInSlot(0).getCount());
        assertEquals(4, menu.getSlot(1).getItem().getCount());
        assertFalse(menu.getSlot(0).mayPlace(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK)));
    }

    /** 1.12.2's own container, which a mod's window is built on. */
    @Test
    void theContainerTakesWhatTheItemCallsAPayment() {
        var beacon = beacon();
        var player = new InventoryBasic("player", false, 36);
        var container = new ContainerBeacon(player, beacon);
        var coin = new Item() {
            @Override
            public boolean isBeaconPayment(ItemStack stack) {
                return true;
            }
        };
        assertTrue(container.getSlot(0).isItemValid(new ItemStack(coin)));
        assertFalse(container.getSlot(0).isItemValid(new ItemStack(Items.STICK)));
        player.setInventorySlotContents(0, new ItemStack(Items.EMERALD, 5)); // the hotbar's first slot is the container's slot 28
        container.transferStackInSlot(null, 28);
        assertEquals(1, beacon.getStackInSlot(0).getCount());
        assertEquals(4, player.getStackInSlot(0).getCount());
    }

    @Test
    void aRenamedBeaconKeepsItsName() {
        var beacon = beacon();
        assertEquals("container.beacon", beacon.getName());
        beacon.setName("Tower");
        assertEquals("Tower", beacon.getName());
        assertTrue(beacon.hasCustomName());
    }
}
