package org.kylebeep.legacyconnector.v1_7_10.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerBeacon;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.BeaconMenu;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's own beacon: its window, and the powers its pyramid allows. That the window shows needs a client. */
class OwnBeacon1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A mod's beacon with a pyramid of so many levels. */
    public static class Own extends TileEntityBeacon {
        Own(int levels) {
            func_146005_c(levels);
        }

        @Override
        public void markDirty() {
        }
    }

    @Test
    void theLevelsAllowThePowers() {
        var one = new Own(1);
        one.setPrimaryEffect(Potion.moveSpeed.id);
        assertEquals(Potion.moveSpeed.id, one.getPrimaryEffect());
        one.setPrimaryEffect(Potion.resistance.id);
        assertEquals(0, one.getPrimaryEffect(), "the second row needs two levels");
        var three = new Own(3);
        three.setSecondaryEffect(Potion.regeneration.id);
        assertEquals(0, three.getSecondaryEffect(), "a second power needs four levels");
        var four = new Own(4);
        four.setPrimaryEffect(Potion.regeneration.id);
        assertEquals(0, four.getPrimaryEffect(), "regeneration is never the first power");
        four.setSecondaryEffect(Potion.regeneration.id);
        assertEquals(Potion.regeneration.id, four.getSecondaryEffect());
    }

    @Test
    void thePowersCostThePaymentInTheTileEntity() {
        var tile = new Own(4);
        BeaconMenu menu = new VanillaWindows1710.Beacon(3, new Inventory(null), tile);
        assertEquals(37, menu.slots.size());
        assertFalse(menu.hasPayment());
        menu.updateEffects(Optional.of(MobEffects.JUMP_BOOST), Optional.empty());
        assertEquals(0, tile.getPrimaryEffect(), "nothing paid");

        tile.setInventorySlotContents(0, new ItemStack(Items.emerald));
        assertTrue(menu.hasPayment());
        menu.updateEffects(Optional.of(MobEffects.JUMP_BOOST), Optional.of(MobEffects.REGENERATION));
        assertEquals(Potion.jump.id, tile.getPrimaryEffect());
        assertEquals(Potion.regeneration.id, tile.getSecondaryEffect());
        assertNull(tile.getStackInSlot(0));
        assertEquals(4, menu.getLevels());
        assertEquals(MobEffects.JUMP_BOOST, menu.getPrimaryEffect());
        assertEquals(MobEffects.REGENERATION, menu.getSecondaryEffect());
    }

    /** The container a mod's own window is built on: its three numbers and its shift clicks. */
    @Test
    void theContainer() {
        var tile = new Own(0);
        var player = new InventoryPlayer(null);
        var container = new ContainerBeacon(player, tile);
        container.updateProgressBar(0, 4);
        container.updateProgressBar(1, Potion.jump.id);
        container.updateProgressBar(2, Potion.regeneration.id);
        assertEquals(4, tile.getLevels());
        assertEquals(Potion.jump.id, tile.getPrimaryEffect());
        assertEquals(Potion.regeneration.id, tile.getSecondaryEffect());
        player.setInventorySlotContents(0, new ItemStack(Items.diamond)); // the hotbar's first slot is the container's slot 28
        container.transferStackInSlot(null, 28);
        assertEquals(Items.diamond, tile.getStackInSlot(0).getItem());
        assertNull(player.getStackInSlot(0));
    }

    @Test
    void onlyAPaymentGoesIntoTheSlot() {
        BeaconMenu menu = new VanillaWindows1710.Beacon(3, new Inventory(null), new Own(1));
        assertTrue(menu.getSlot(0).mayPlace(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND)));
        assertFalse(menu.getSlot(0).mayPlace(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK)));
        assertEquals(1, menu.getSlot(0).getMaxStackSize());
    }
}
