package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.world.BlockEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.GridWorld1710;

/** A mod's block that calls 1.7.10's own harvestBlock: fortune, silk touch, the harvesting player and Forge's drops event. */
class Harvest1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Listener {
        final List<BlockEvent.HarvestDropsEvent> heard = new ArrayList<>();
        Float chance;
        ItemStack more;

        @SubscribeEvent
        public void drops(BlockEvent.HarvestDropsEvent event) {
            heard.add(event);
            if (chance != null) event.dropChance = chance;
            if (more != null) event.drops.add(more);
        }
    }

    private final Listener listener = new Listener();
    private final Ore ore = new Ore();
    private World world;
    private Digger digger;

    @BeforeEach
    void listen() throws Exception {
        MinecraftForge.EVENT_BUS.register(listener);
        world = Allocated.of(GridWorld1710.class).reset();
        world.rand = new Random(1);
        digger = Allocated.of(Digger.class);
    }

    @AfterEach
    void leave() {
        MinecraftForge.EVENT_BUS.unregister(listener);
    }

    /** Made without a constructor. */
    static class Digger extends EntityPlayerMP {
        float exhaustion;
        boolean silk;
        int fortune;

        private Digger() {
            super((net.minecraft.server.level.ServerPlayer) null);
        }

        @Override public net.minecraft.world.entity.player.Player mcc$player() { return null; }
        @Override public void addExhaustion(float amount) { exhaustion += amount; }

        @Override
        public ItemStack getHeldItem() {
            var pick = new ItemStack(Items.iron_pickaxe);
            if (silk) pick.addEnchantment(Enchantment.silkTouch, 1);
            if (fortune > 0) pick.addEnchantment(Enchantment.fortune, fortune);
            return pick;
        }
    }

    /** Drops an apple; what goes into the world is caught. */
    static class Ore extends Block {
        final List<Integer> fortunes = new ArrayList<>();
        final List<EntityPlayer> players = new ArrayList<>();
        boolean tile;
        boolean silk = true;

        Ore() {
            super(Material.rock);
        }

        @Override public boolean hasTileEntity(int meta) { return tile; }
        @Override public boolean canSilkHarvest() { return silk; }
        @Override public ItemStack createStackedBlock(int meta) { return new ItemStack(Items.diamond); }

        @Override
        public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
            fortunes.add(fortune);
            players.add(harvesters.get());
            var drops = new ArrayList<ItemStack>();
            drops.add(new ItemStack(Items.apple));
            return drops;
        }

        List<ItemStack> harvested(World world, EntityPlayer player) {
            captureDrops.set(true);
            capturedDrops.get().clear();
            try {
                harvestBlock(world, player, 0, 64, 0, 3);
                return List.copyOf(capturedDrops.get());
            } finally {
                captureDrops.set(false);
                capturedDrops.get().clear();
            }
        }
    }

    @Test
    void theToolsFortuneAndThePlayerReachTheDrops() {
        digger.fortune = 3;
        var out = ore.harvested(world, digger);
        assertEquals(List.of(3), ore.fortunes);
        assertSame(digger, ore.players.get(0));
        assertEquals(1, out.size());
        assertSame(Items.apple, out.get(0).getItem());
        assertEquals(0.025F, digger.exhaustion);
        assertEquals(1, listener.heard.size());
        var event = listener.heard.get(0);
        assertSame(digger, event.harvester);
        assertEquals(3, event.fortuneLevel);
        assertEquals(3, event.blockMetadata);
        assertFalse(event.isSilkTouching);
    }

    @Test
    void silkTouchDropsTheBlockItselfTileEntityOrNot() {
        digger.silk = true;
        ore.tile = true; // its own canSilkHarvest() says yes all the same
        var out = ore.harvested(world, digger);
        assertEquals(1, out.size());
        assertSame(Items.diamond, out.get(0).getItem());
        assertTrue(ore.fortunes.isEmpty());
        assertTrue(listener.heard.get(0).isSilkTouching);
        ore.silk = false;
        assertSame(Items.apple, ore.harvested(world, digger).get(0).getItem());
    }

    @Test
    void theBaseAnswerLooksAtTheTileEntityOfThatMetadata() {
        class Half extends Block {
            Half() {
                super(Material.rock);
            }

            @Override public boolean hasTileEntity(int meta) { return meta == 5; }
        }
        var half = new Half();
        assertTrue(half.canSilkHarvest(world, digger, 0, 64, 0, 0));
        assertFalse(half.canSilkHarvest(world, digger, 0, 64, 0, 5));
        assertTrue(half.canSilkHarvest(), "the metadata is forgotten after the call");
    }

    @Test
    void theListenerEditsDropsAndChance() {
        listener.more = new ItemStack(Items.stick);
        assertEquals(2, ore.harvested(world, digger).size());
        listener.chance = -1F;
        assertTrue(ore.harvested(world, digger).isEmpty());
    }

    @Test
    void nothingDropsWhileForgePutsBlocksBack() {
        World.mcc$set$restoringBlockSnapshots(world, true);
        assertTrue(ore.harvested(world, digger).isEmpty());
        assertTrue(ore.fortunes.isEmpty());
    }
}
