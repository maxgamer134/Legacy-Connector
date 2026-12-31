package org.kylebeep.legacyconnector.v1_7_10.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockClay;
import legacyconnector.v1_7_10.net.minecraft.block.BlockDropper;
import legacyconnector.v1_7_10.net.minecraft.block.BlockHardenedClay;
import legacyconnector.v1_7_10.net.minecraft.block.BlockNetherWart;
import legacyconnector.v1_7_10.net.minecraft.block.BlockNote;
import legacyconnector.v1_7_10.net.minecraft.block.BlockRedstoneLight;
import legacyconnector.v1_7_10.net.minecraft.block.BlockRedstoneOre;
import legacyconnector.v1_7_10.net.minecraft.block.BlockSnowBlock;
import legacyconnector.v1_7_10.net.minecraft.block.BlockSponge;
import legacyconnector.v1_7_10.net.minecraft.block.BlockStoneSlab;
import legacyconnector.v1_7_10.net.minecraft.block.material.MapColor;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDispenser;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDropper;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.GridWorld1710;
import testmod1710.MissingKinds1710;

/** The ten vanilla block classes the shim did not have: a mod's block built on one was plain stone without a tab, a tick or a tile entity. */
class MissingKinds1710Test {
    private GridWorld1710 world;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta(); // the slab kinds are stacks with a metadata value
    }

    @BeforeEach
    void empty() throws Exception {
        world = Allocated.of(GridWorld1710.class).reset();
        world.rand = new Random(5);
    }

    private static void is(Block block, Material material, CreativeTabs tab, boolean ticks) {
        String kind = block.getClass().getSimpleName();
        assertSame(material, block.getMaterial(), kind);
        assertSame(tab, block.getCreativeTabToDisplayOn(), kind);
        assertEquals(ticks, block.getTickRandomly(), kind);
    }

    @Test
    void whatTheConstructorsSay() {
        is(new MissingKinds1710.Clay(), Material.clay, CreativeTabs.tabBlock, false);
        is(new MissingKinds1710.Baked(), Material.rock, CreativeTabs.tabBlock, false);
        is(new MissingKinds1710.Sponge(), Material.sponge, CreativeTabs.tabBlock, false);
        is(new MissingKinds1710.Snow(), Material.craftedSnow, CreativeTabs.tabBlock, true);
        is(new MissingKinds1710.Wart(), Material.plants, null, true);
        is(new MissingKinds1710.Note(), Material.wood, CreativeTabs.tabRedstone, false);
        is(new MissingKinds1710.Dispenser(), Material.rock, CreativeTabs.tabRedstone, false);
        is(new MissingKinds1710.Dropper(), Material.rock, CreativeTabs.tabRedstone, false);
        is(new MissingKinds1710.Lamp(true), Material.redstoneLight, null, false);
        is(new MissingKinds1710.Redstone(true), Material.rock, null, true);
        is(new MissingKinds1710.Redstone(false), Material.rock, null, false);
        is(new MissingKinds1710.Slab(false), Material.rock, CreativeTabs.tabBlock, false);
        assertEquals(15, new MissingKinds1710.Lamp(true).getLightValue());
        assertEquals(0, new MissingKinds1710.Lamp(false).getLightValue());
        assertSame(MapColor.adobeColor, new MissingKinds1710.Baked().getMapColor(0));
        assertEquals(0.25, new MissingKinds1710.Wart().getBlockBoundsMaxY(), 1e-6);
    }

    @Test
    void theGamesOwnBlocksAreOfThem() {
        assertInstanceOf(BlockClay.class, Blocks.clay);
        assertInstanceOf(BlockHardenedClay.class, Blocks.hardened_clay);
        assertInstanceOf(BlockSponge.class, Blocks.sponge);
        assertInstanceOf(BlockSnowBlock.class, Blocks.snow);
        assertInstanceOf(BlockNetherWart.class, Blocks.nether_wart);
        assertInstanceOf(BlockNote.class, Blocks.noteblock);
        assertInstanceOf(BlockDropper.class, Blocks.dropper);
        assertInstanceOf(BlockRedstoneLight.class, Blocks.lit_redstone_lamp);
        assertInstanceOf(BlockRedstoneOre.class, Blocks.redstone_ore);
        assertInstanceOf(BlockStoneSlab.class, Blocks.stone_slab);
        assertSame(Items.clay_ball, Blocks.clay.getItemDropped(0, new Random(), 0));
    }

    @Test
    void wartGrowsOnSoulSand() {
        Block wart = new MissingKinds1710.Wart();
        world.setBlock(0, 9, 0, Blocks.soul_sand);
        world.setBlock(0, 10, 0, wart);
        assertTrue(wart.canBlockStay(world, 0, 10, 0));
        Random random = new Random(1);
        for (int i = 0; i < 300; i++) wart.updateTick(world, 0, 10, 0, random);
        assertEquals(3, world.getBlockMetadata(0, 10, 0));
        assertEquals(1, wart.getDrops(world, 0, 10, 0, 2, 0).size());
        Set<Integer> ripe = new HashSet<>();
        for (int i = 0; i < 100; i++) ripe.add(wart.getDrops(world, 0, 10, 0, 3, 0).size());
        assertEquals(Set.of(2, 3, 4), ripe);
    }

    @Test
    void aNoteBlockIsPlayedByAPulse() {
        MissingKinds1710.Note note = new MissingKinds1710.Note();
        TileEntityNote tile = assertInstanceOf(TileEntityNote.class, note.createNewTileEntity(world, 0));
        world.setBlock(0, 9, 0, Blocks.stone);
        world.setBlock(0, 10, 0, note);
        world.setTileEntity(0, 10, 0, tile);
        world.powered = true;
        note.onNeighborBlockChange(world, 0, 10, 0, Blocks.stone);
        note.onNeighborBlockChange(world, 0, 10, 0, Blocks.stone);
        assertEquals(List.of("event 1 0"), world.log, "once per pulse, over stone the bass drum");
        assertTrue(TileEntityNote.mcc$get$previousRedstoneState(tile));
    }

    @Test
    void aLampBecomesTheGames() {
        world.powered = true;
        Block lamp = new MissingKinds1710.Lamp(false);
        world.setBlock(0, 10, 0, lamp);
        lamp.onNeighborBlockChange(world, 0, 10, 0, Blocks.stone);
        assertSame(Blocks.lit_redstone_lamp, world.getBlock(0, 10, 0));
    }

    @Test
    void aDispenserTakesEachPulseOnce() throws Exception {
        List<String> asked = new ArrayList<>();
        MissingKinds1710.Dispenser dispenser = new MissingKinds1710.Dispenser();
        Ticking ticking = Allocated.of(Ticking.class);
        ticking.reset();
        ticking.asked = asked;
        ticking.setBlock(0, 10, 0, dispenser, 3, 2);
        ticking.powered = true;
        dispenser.onNeighborBlockChange(ticking, 0, 10, 0, Blocks.stone);
        dispenser.onNeighborBlockChange(ticking, 0, 10, 0, Blocks.stone);
        assertEquals(List.of("4"), asked);
        assertEquals(11, ticking.getBlockMetadata(0, 10, 0));
        ticking.powered = false;
        dispenser.onNeighborBlockChange(ticking, 0, 10, 0, Blocks.stone);
        assertEquals(3, ticking.getBlockMetadata(0, 10, 0));
        assertInstanceOf(TileEntityDispenser.class, dispenser.createNewTileEntity(world, 0));
        assertInstanceOf(TileEntityDropper.class, new MissingKinds1710.Dropper().createNewTileEntity(world, 0));
    }

    /** Notes the delays of the updates it is asked for. */
    public static class Ticking extends GridWorld1710 {
        public List<String> asked;
        @Override public void scheduleBlockUpdate(int x, int y, int z, Block block, int delay) { asked.add("" + delay); }
    }

    @Test
    void redstoneOreGivesDustAndExperience() {
        Block ore = new MissingKinds1710.Redstone(false);
        Random random = new Random(2);
        assertSame(Items.redstone, ore.getItemDropped(0, random, 0));
        for (int i = 0; i < 50; i++) {
            int n = ore.quantityDropped(random), xp = ore.getExpDrop(null, 0, 0);
            assertTrue(n == 4 || n == 5);
            assertTrue(xp >= 1 && xp <= 5);
        }
    }

    @Test
    void fortuneMultipliesAModsGem() {
        Block gem = new MissingKinds1710.Gem();
        Random random = new Random(3);
        Set<Integer> found = new HashSet<>();
        for (int i = 0; i < 300; i++) found.add(gem.quantityDroppedWithBonus(3, random));
        assertEquals(Set.of(1, 2, 3, 4), found);
        assertEquals(1, gem.quantityDroppedWithBonus(0, random));
        assertEquals(0, gem.getExpDrop(null, 0, 0));
    }

    @Test
    void slabKinds() {
        BlockStoneSlab slab = new MissingKinds1710.Slab(false);
        assertTrue(slab.getFullSlabName(4).endsWith(".brick"));
        List<Object> items = new ArrayList<>();
        slab.getSubBlocks(Items.stick, null, items);
        assertEquals(7, items.size(), "all but the old wooden one");
        assertNull(new MissingKinds1710.Wart().getItemDropped(3, new Random(), 0));
        assertFalse(slab.isOpaqueCube());
    }
}
