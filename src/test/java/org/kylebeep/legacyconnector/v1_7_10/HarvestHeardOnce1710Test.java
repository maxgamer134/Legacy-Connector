package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory;
import legacyconnector.v1_7_10.net.minecraftforge.event.world.BlockEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A block whose own drop method posts Forge's harvest event (Pam's HarvestCraft's crops): the game's list of its drops is announced by the game's event. */
class HarvestHeardOnce1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Listener {
        int heard;

        @SubscribeEvent
        public void drops(BlockEvent.HarvestDropsEvent event) {
            heard++;
            event.drops.add(new ItemStack(Items.diamond));
        }
    }

    private static final class Crop extends Block {
        List<Item> made;

        Crop() {
            super(Material.plants);
        }

        @Override
        public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {
            ArrayList<ItemStack> drops = new ArrayList<>(List.of(new ItemStack(Items.wheat)));
            ForgeEventFactory.fireBlockHarvesting(drops, world, this, x, y, z, meta, fortune, chance, false, null);
            made = drops.stream().map(ItemStack::getItem).toList();
        }
    }

    @Test
    void theGamesListIsLeftToTheGamesEvent() {
        var listener = new Listener();
        var crop = new Crop();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            crop.mcc$listDrops(null, 1, 64, 2, 7, 1.0F, 0);
            assertEquals(0, listener.heard);
            assertEquals(List.of(Items.wheat), crop.made);
            crop.dropBlockAsItemWithChance(null, 1, 64, 2, 7, 1.0F, 0);
            assertEquals(1, listener.heard);
            assertEquals(List.of(Items.wheat, Items.diamond), crop.made);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }
}
